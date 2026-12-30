package com.campus.lostfound.config;

import lombok.Data;
import org.springframework.boot.context.properties.ConfigurationProperties;
import org.springframework.stereotype.Component;

/**
 * 业务自定义配置项（对应 application.yml 中的 campus.*）
 */
@Data
@Component
@ConfigurationProperties(prefix = "campus")
public class CampusProperties {

    private Jwt jwt = new Jwt();
    private Upload upload = new Upload();
    private Match match = new Match();
    private Deploy deploy = new Deploy();

    @Data
    public static class Jwt {
        /** 签名密钥 */
        private String secret;
        /** 有效期（毫秒） */
        private Long expire = 604800000L;
    }

    @Data
    public static class Upload {
        /** 图片存储目录 */
        private String dir = "./uploads";
        /** 允许的 MIME 类型 */
        private String allowTypes = "image/jpeg,image/png,image/gif,image/webp";
        /** 单文件大小上限（字节） */
        private Long maxSize = 5242880L;
    }

    @Data
    public static class Match {
        /** 候选结果展示阈值 */
        private Integer threshold = 60;
        /** 候选结果最多返回条数 */
        private Integer topN = 10;
        /** 类别权重 */
        private Double weightCategory = 0.25;
        /** 地点权重 */
        private Double weightPlace = 0.20;
        /** 时间权重 */
        private Double weightTime = 0.20;
        /** 描述（含标签）权重 */
        private Double weightDesc = 0.20;
        /** 辅助属性权重 */
        private Double weightAttr = 0.15;
    }

    /**
     * 部署信息：仅用于自检/健康检查接口回显，
     * 让运维一眼确认"当前跑的是哪套环境、哪个版本"，不参与业务逻辑。
     */
    @Data
    public static class Deploy {
        /** 环境标识：local / test / prod，来自环境变量 DEPLOY_ENV */
        private String envName = "local";
        /** 版本号，来自环境变量 APP_VERSION */
        private String version = "1.0.0";
    }
}
