package com.campus.lostfound.config;

import com.campus.lostfound.auth.AuthInterceptor;
import com.campus.lostfound.auth.JwtUtils;
import jakarta.annotation.PostConstruct;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.context.annotation.Configuration;
import org.springframework.core.convert.converter.Converter;
import org.springframework.format.FormatterRegistry;
import org.springframework.web.servlet.config.annotation.CorsRegistry;
import org.springframework.web.servlet.config.annotation.InterceptorRegistry;
import org.springframework.web.servlet.config.annotation.ResourceHandlerRegistry;
import org.springframework.web.servlet.config.annotation.WebMvcConfigurer;

import java.io.File;
import java.nio.file.Path;
import java.nio.file.Paths;
import java.time.LocalDate;
import java.time.LocalDateTime;
import java.time.format.DateTimeFormatter;

/**
 * Web MVC 配置：跨域、登录拦截器、上传目录静态映射
 */
@Slf4j
@Configuration
@RequiredArgsConstructor
public class WebMvcConfig implements WebMvcConfigurer {

    private final JwtUtils jwtUtils;
    private final CampusProperties properties;

    /** 允许前端开发服务器跨域访问（前后端分离部署时使用） */
    @Override
    public void addCorsMappings(CorsRegistry registry) {
        registry.addMapping("/**")
                .allowedOriginPatterns("*")
                .allowedMethods("GET", "POST", "PUT", "DELETE", "OPTIONS")
                .allowedHeaders("*")
                .allowCredentials(true)
                .maxAge(3600);
    }

    @Override
    public void addInterceptors(InterceptorRegistry registry) {
        registry.addInterceptor(new AuthInterceptor(jwtUtils))
                .addPathPatterns("/api/**")
                .excludePathPatterns("/api/probe/**", "/error");
    }

    /**
     * 注册查询参数中的日期时间转换器。
     * <p>
     * Spring MVC 默认只能把 "2026-10-08T15:20" 这类 ISO 格式绑定到 LocalDateTime，
     * 而前端日期选择器提交的是 "2026-10-08 15:20:00"（空格分隔），
     * 若不注册转换器会导致筛选接口报 400。此处兼容三种常见写法。
     */
    @Override
    public void addFormatters(FormatterRegistry registry) {
        registry.addConverter(new Converter<String, LocalDateTime>() {

            private final DateTimeFormatter[] dateTimePatterns = {
                    DateTimeFormatter.ofPattern("yyyy-MM-dd HH:mm:ss"),
                    DateTimeFormatter.ofPattern("yyyy-MM-dd HH:mm")
            };
            private final DateTimeFormatter datePattern = DateTimeFormatter.ofPattern("yyyy-MM-dd");

            @Override
            public LocalDateTime convert(String source) {
                String text = source == null ? "" : source.trim();
                if (text.isEmpty()) {
                    return null;
                }
                for (DateTimeFormatter formatter : dateTimePatterns) {
                    try {
                        return LocalDateTime.parse(text, formatter);
                    } catch (Exception ignored) {
                        // 继续尝试下一种格式
                    }
                }
                try {
                    return LocalDate.parse(text, datePattern).atStartOfDay();
                } catch (Exception ignored) {
                    // 继续尝试 ISO 格式
                }
                try {
                    // 兜底：支持 2026-10-08T15:20:00 这类 ISO 写法
                    return LocalDateTime.parse(text);
                } catch (Exception e) {
                    throw new IllegalArgumentException(
                            "时间格式不正确，应为 yyyy-MM-dd HH:mm:ss，实际为：" + source);
                }
            }
        });
    }

    /** 把上传目录映射为可访问的静态资源路径 */
    @Override
    public void addResourceHandlers(ResourceHandlerRegistry registry) {
        Path dir = Paths.get(properties.getUpload().getDir()).toAbsolutePath().normalize();
        registry.addResourceHandler("/uploads/**")
                .addResourceLocations("file:" + dir + File.separator);
        log.info("上传文件访问路径：/uploads/**  ->  {}", dir);
    }

    /** 启动时确保上传目录存在 */
    @PostConstruct
    public void initUploadDir() {
        File dir = Paths.get(properties.getUpload().getDir()).toAbsolutePath().normalize().toFile();
        if (!dir.exists() && dir.mkdirs()) {
            log.info("已创建上传目录：{}", dir.getAbsolutePath());
        }
    }
}
