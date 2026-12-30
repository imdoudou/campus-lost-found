package com.campus.lostfound.controller;

import com.campus.lostfound.common.R;
import com.campus.lostfound.config.CampusProperties;
import lombok.RequiredArgsConstructor;
import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

import javax.sql.DataSource;
import java.sql.Connection;
import java.sql.DatabaseMetaData;
import java.time.LocalDateTime;
import java.time.format.DateTimeFormatter;
import java.util.LinkedHashMap;
import java.util.Map;

/**
 * 运维探针接口（部署上线用，公开访问、不需要登录）
 * <p>
 * 三个接口定位不同，配合 Nginx / 负载均衡 / 云平台健康检查使用：
 * <ul>
 *   <li>{@code /api/probe/health} 存活探针（liveness）：只证明进程还在，不碰数据库，
 *       恒返回 200。用于"要不要重启进程"。</li>
 *   <li>{@code /api/probe/ready} 就绪探针（readiness）：实际检测数据库连通性，
 *       不通返回 HTTP 503。用于"要不要把流量摘走"，避免请求打到连不上库的实例。</li>
 *   <li>{@code /api/probe/ping} 环境自检：返回数据库产品/版本等明细，供部署后人工核对，
 *       同时兼容已有的自动化测试脚本。</li>
 * </ul>
 * 这三个接口在 {@code WebMvcConfig} 中被排除在登录拦截器之外，
 * 因此返回内容里不包含任何口令、密钥等敏感信息。
 */
@RestController
@RequestMapping("/api/probe")
@RequiredArgsConstructor
public class ProbeController {

    private static final DateTimeFormatter TIME_FORMAT =
            DateTimeFormatter.ofPattern("yyyy-MM-dd HH:mm:ss");

    private final DataSource dataSource;
    private final CampusProperties properties;

    /**
     * 存活探针：不访问数据库，只要 Java 进程能处理请求就返回 200。
     * 用于容器 livenessProbe / 进程守护脚本。
     */
    @GetMapping("/health")
    public R<Map<String, Object>> health() {
        Map<String, Object> info = new LinkedHashMap<>();
        info.put("status", "UP");
        info.put("service", "campus-lost-found");
        info.put("env", properties.getDeploy().getEnvName());
        info.put("version", properties.getDeploy().getVersion());
        info.put("time", LocalDateTime.now().format(TIME_FORMAT));
        // 运行时长与堆内存：便于判断是否频繁重启、是否内存吃紧
        info.put("uptimeSeconds", java.lang.management.ManagementFactory
                .getRuntimeMXBean().getUptime() / 1000);
        Runtime rt = Runtime.getRuntime();
        info.put("heapUsedMb", (rt.totalMemory() - rt.freeMemory()) / 1024 / 1024);
        info.put("heapMaxMb", rt.maxMemory() / 1024 / 1024);
        return R.ok(info);
    }

    /**
     * 就绪探针：真的去数据库取一次连接。
     * 数据库不可用时返回 HTTP 503（而不是 200 + code:500），
     * 这样 Nginx / K8s / 云平台才能正确判定"该实例不可用"。
     */
    @GetMapping("/ready")
    public ResponseEntity<R<Map<String, Object>>> ready() {
        Map<String, Object> info = new LinkedHashMap<>();
        info.put("service", "campus-lost-found");
        info.put("env", properties.getDeploy().getEnvName());
        long begin = System.currentTimeMillis();
        try (Connection conn = dataSource.getConnection()) {
            boolean valid = conn.isValid(2);
            info.put("db", valid ? "UP" : "DOWN");
            info.put("dbProduct", conn.getMetaData().getDatabaseProductName());
            info.put("dbLatencyMs", System.currentTimeMillis() - begin);
            if (!valid) {
                return ResponseEntity.status(HttpStatus.SERVICE_UNAVAILABLE)
                        .body(R.build(503, "数据库连接不可用", info));
            }
            return ResponseEntity.ok(R.ok(info));
        } catch (Exception e) {
            info.put("db", "DOWN");
            // 只回显异常类型，避免把连接串、账号等细节暴露到公网
            info.put("error", e.getClass().getSimpleName());
            return ResponseEntity.status(HttpStatus.SERVICE_UNAVAILABLE)
                    .body(R.build(503, "数据库连接失败", info));
        }
    }

    /**
     * 环境自检：部署完成后人工核对用（数据库产品/版本、当前环境与版本号）。
     */
    @GetMapping("/ping")
    public R<Map<String, Object>> ping() {
        Map<String, Object> info = new LinkedHashMap<>();
        info.put("service", "campus-lost-found");
        info.put("env", properties.getDeploy().getEnvName());
        info.put("version", properties.getDeploy().getVersion());
        info.put("java", System.getProperty("java.version"));
        try (Connection conn = dataSource.getConnection()) {
            DatabaseMetaData meta = conn.getMetaData();
            info.put("dbProduct", meta.getDatabaseProductName());
            info.put("dbVersion", meta.getDatabaseProductVersion());
            // 连接串里可能带参数，先把可能存在的口令片段隐去再回显
            info.put("dbUrl", String.valueOf(meta.getURL())
                    .replaceAll("(?i)(password=)[^&;]*", "$1***"));
            info.put("dbOk", true);
        } catch (Exception e) {
            info.put("dbOk", false);
            info.put("dbError", e.getMessage());
        }
        return R.ok(info);
    }
}
