-- =====================================================================
--  基于物品特征匹配的校园失物招领平台 —— 数据库初始化脚本
--  数据库：MySQL 8.x    字符集：utf8mb4
--  说明：包含表结构、索引、初始账号、物品分类、标签库、
--        模拟业务数据（含人工标注的匹配测试集）
-- =====================================================================

CREATE DATABASE IF NOT EXISTS `campus_lost_found`
    DEFAULT CHARACTER SET utf8mb4 COLLATE utf8mb4_general_ci;

USE `campus_lost_found`;

SET NAMES utf8mb4;
SET FOREIGN_KEY_CHECKS = 0;

-- ---------------------------------------------------------------------
-- 1. 用户表
-- ---------------------------------------------------------------------
DROP TABLE IF EXISTS `sys_user`;
CREATE TABLE `sys_user` (
    `id`          BIGINT       NOT NULL AUTO_INCREMENT COMMENT '用户ID',
    `username`    VARCHAR(50)  NOT NULL COMMENT '登录用户名',
    `password`    VARCHAR(100) NOT NULL COMMENT '密码（BCrypt 哈希，不存明文）',
    `real_name`   VARCHAR(50)           DEFAULT NULL COMMENT '真实姓名',
    `phone`       VARCHAR(20)           DEFAULT NULL COMMENT '联系电话',
    `email`       VARCHAR(100)          DEFAULT NULL COMMENT '邮箱',
    `role`        VARCHAR(20)  NOT NULL DEFAULT 'USER' COMMENT '角色：USER 普通用户 / ADMIN 管理员',
    `status`      TINYINT      NOT NULL DEFAULT 1 COMMENT '账号状态：1 正常 / 0 禁用',
    `create_time` DATETIME     NOT NULL DEFAULT CURRENT_TIMESTAMP COMMENT '注册时间',
    `update_time` DATETIME     NOT NULL DEFAULT CURRENT_TIMESTAMP ON UPDATE CURRENT_TIMESTAMP COMMENT '更新时间',
    PRIMARY KEY (`id`),
    UNIQUE KEY `uk_username` (`username`),
    KEY `idx_role_status` (`role`, `status`)
) ENGINE = InnoDB DEFAULT CHARSET = utf8mb4 COMMENT = '用户表';

-- ---------------------------------------------------------------------
-- 2. 物品分类表
-- ---------------------------------------------------------------------
DROP TABLE IF EXISTS `item_category`;
CREATE TABLE `item_category` (
    `id`          BIGINT      NOT NULL AUTO_INCREMENT COMMENT '分类ID',
    `name`        VARCHAR(50) NOT NULL COMMENT '分类名称',
    `sort`        INT         NOT NULL DEFAULT 0 COMMENT '排序号',
    `status`      TINYINT     NOT NULL DEFAULT 1 COMMENT '状态：1 启用 / 0 停用',
    `create_time` DATETIME    NOT NULL DEFAULT CURRENT_TIMESTAMP COMMENT '创建时间',
    PRIMARY KEY (`id`),
    UNIQUE KEY `uk_category_name` (`name`)
) ENGINE = InnoDB DEFAULT CHARSET = utf8mb4 COMMENT = '物品分类表';

-- ---------------------------------------------------------------------
-- 3. 物品标签表（本项目的创新点：通过标签比对提升匹配效果）
-- ---------------------------------------------------------------------
DROP TABLE IF EXISTS `item_tag`;
CREATE TABLE `item_tag` (
    `id`          BIGINT      NOT NULL AUTO_INCREMENT COMMENT '标签ID',
    `name`        VARCHAR(30) NOT NULL COMMENT '标签名称',
    `tag_group`   VARCHAR(20) NOT NULL DEFAULT 'FEATURE' COMMENT '标签分组：COLOR 颜色 / BRAND 品牌 / SCENE 场景 / FEATURE 特征',
    `sort`        INT         NOT NULL DEFAULT 0 COMMENT '排序号',
    `status`      TINYINT     NOT NULL DEFAULT 1 COMMENT '状态：1 启用 / 0 停用',
    `create_time` DATETIME    NOT NULL DEFAULT CURRENT_TIMESTAMP COMMENT '创建时间',
    PRIMARY KEY (`id`),
    UNIQUE KEY `uk_tag_name` (`name`),
    KEY `idx_tag_group` (`tag_group`, `status`)
) ENGINE = InnoDB DEFAULT CHARSET = utf8mb4 COMMENT = '物品标签表';

-- ---------------------------------------------------------------------
-- 4. 物品信息表（失物 LOST 与招领 FOUND 统一存储，通过 post_type 区分）
-- ---------------------------------------------------------------------
DROP TABLE IF EXISTS `item_post`;
CREATE TABLE `item_post` (
    `id`             BIGINT       NOT NULL AUTO_INCREMENT COMMENT '记录ID',
    `user_id`        BIGINT       NOT NULL COMMENT '发布者ID',
    `category_id`    BIGINT       NOT NULL COMMENT '物品分类ID',
    `post_type`      VARCHAR(10)  NOT NULL COMMENT '信息类型：LOST 失物 / FOUND 招领',
    `title`          VARCHAR(100) NOT NULL COMMENT '物品名称（标题）',
    `description`    VARCHAR(1000)         DEFAULT NULL COMMENT '外观特征与文字描述',
    `color`          VARCHAR(30)           DEFAULT NULL COMMENT '颜色',
    `brand`          VARCHAR(50)           DEFAULT NULL COMMENT '品牌',
    `model_no`       VARCHAR(50)           DEFAULT NULL COMMENT '型号',
    `place`          VARCHAR(100)          DEFAULT NULL COMMENT '丢失/拾获地点',
    `occur_time`     DATETIME              DEFAULT NULL COMMENT '丢失/拾获时间',
    `contact`        VARCHAR(100)          DEFAULT NULL COMMENT '联系方式（仅对本人与管理员可见）',
    `secret_feature` VARCHAR(500)          DEFAULT NULL COMMENT '不公开的核验特征，用于认领核验',
    `status`         VARCHAR(20)  NOT NULL DEFAULT 'PENDING'
        COMMENT '业务状态：PENDING 待审核 / APPROVED 已通过 / REJECTED 已驳回 / WITHDRAWN 已撤回 / CLOSED 已关闭',
    `claim_status`   VARCHAR(20)  NOT NULL DEFAULT 'NONE'
        COMMENT '认领状态：NONE 无申请 / PENDING 待审核 / CLAIMED 已通过待交接 / FINISHED 已归还',
    `audit_opinion`  VARCHAR(255)          DEFAULT NULL COMMENT '审核意见',
    `view_count`     INT          NOT NULL DEFAULT 0 COMMENT '浏览次数',
    `create_time`    DATETIME     NOT NULL DEFAULT CURRENT_TIMESTAMP COMMENT '发布时间',
    `update_time`    DATETIME     NOT NULL DEFAULT CURRENT_TIMESTAMP ON UPDATE CURRENT_TIMESTAMP COMMENT '更新时间',
    PRIMARY KEY (`id`),
    KEY `idx_type_status` (`post_type`, `status`),
    KEY `idx_category` (`category_id`),
    KEY `idx_place` (`place`),
    KEY `idx_occur_time` (`occur_time`),
    KEY `idx_user` (`user_id`),
    KEY `idx_create_time` (`create_time`)
) ENGINE = InnoDB DEFAULT CHARSET = utf8mb4 COMMENT = '物品信息表（失物与招领）';

-- ---------------------------------------------------------------------
-- 5. 记录-标签关联表
-- ---------------------------------------------------------------------
DROP TABLE IF EXISTS `item_tag_rel`;
CREATE TABLE `item_tag_rel` (
    `id`      BIGINT NOT NULL AUTO_INCREMENT COMMENT '主键',
    `post_id` BIGINT NOT NULL COMMENT '物品记录ID',
    `tag_id`  BIGINT NOT NULL COMMENT '标签ID',
    PRIMARY KEY (`id`),
    UNIQUE KEY `uk_post_tag` (`post_id`, `tag_id`),
    KEY `idx_rel_tag` (`tag_id`)
) ENGINE = InnoDB DEFAULT CHARSET = utf8mb4 COMMENT = '物品记录与标签的关联表';

-- ---------------------------------------------------------------------
-- 6. 物品图片表
-- ---------------------------------------------------------------------
DROP TABLE IF EXISTS `item_image`;
CREATE TABLE `item_image` (
    `id`          BIGINT       NOT NULL AUTO_INCREMENT COMMENT '图片ID',
    `post_id`     BIGINT       NOT NULL COMMENT '物品记录ID',
    `path`        VARCHAR(255) NOT NULL COMMENT '存储路径（相对路径）',
    `file_name`   VARCHAR(255)          DEFAULT NULL COMMENT '原始文件名',
    `file_type`   VARCHAR(50)           DEFAULT NULL COMMENT '文件类型',
    `file_size`   BIGINT                DEFAULT 0 COMMENT '文件大小（字节）',
    `upload_time` DATETIME     NOT NULL DEFAULT CURRENT_TIMESTAMP COMMENT '上传时间',
    PRIMARY KEY (`id`),
    KEY `idx_image_post` (`post_id`)
) ENGINE = InnoDB DEFAULT CHARSET = utf8mb4 COMMENT = '物品图片表';

-- ---------------------------------------------------------------------
-- 7. 认领申请表（只关联招领记录，失物记录不可被认领）
-- ---------------------------------------------------------------------
DROP TABLE IF EXISTS `claim_application`;
CREATE TABLE `claim_application` (
    `id`            BIGINT       NOT NULL AUTO_INCREMENT COMMENT '申请ID',
    `post_id`       BIGINT       NOT NULL COMMENT '招领记录ID',
    `applicant_id`  BIGINT       NOT NULL COMMENT '申请人ID',
    `verify_desc`   VARCHAR(1000) NOT NULL COMMENT '核验描述（用于证明物品归属的私密特征）',
    `contact`       VARCHAR(100)          DEFAULT NULL COMMENT '申请人联系方式',
    `status`        VARCHAR(20)  NOT NULL DEFAULT 'PENDING'
        COMMENT '申请状态：PENDING 待审核 / APPROVED 审核通过 / REJECTED 审核拒绝 / FINISHED 已完成归还 / CANCELED 已撤销',
    `audit_opinion` VARCHAR(500)          DEFAULT NULL COMMENT '审核意见',
    `auditor_id`    BIGINT                DEFAULT NULL COMMENT '审核人ID',
    `create_time`   DATETIME     NOT NULL DEFAULT CURRENT_TIMESTAMP COMMENT '申请时间',
    `audit_time`    DATETIME              DEFAULT NULL COMMENT '审核时间',
    PRIMARY KEY (`id`),
    KEY `idx_claim_post` (`post_id`, `status`),
    KEY `idx_claim_applicant` (`applicant_id`)
) ENGINE = InnoDB DEFAULT CHARSET = utf8mb4 COMMENT = '认领申请表';

-- ---------------------------------------------------------------------
-- 8. 线索表（针对失物记录提供寻物线索）
-- ---------------------------------------------------------------------
DROP TABLE IF EXISTS `clue_record`;
CREATE TABLE `clue_record` (
    `id`          BIGINT        NOT NULL AUTO_INCREMENT COMMENT '线索ID',
    `post_id`     BIGINT        NOT NULL COMMENT '失物记录ID',
    `user_id`     BIGINT        NOT NULL COMMENT '提供线索的用户ID',
    `content`     VARCHAR(1000) NOT NULL COMMENT '线索内容',
    `contact`     VARCHAR(100)           DEFAULT NULL COMMENT '联系方式',
    `create_time` DATETIME      NOT NULL DEFAULT CURRENT_TIMESTAMP COMMENT '提交时间',
    PRIMARY KEY (`id`),
    KEY `idx_clue_post` (`post_id`)
) ENGINE = InnoDB DEFAULT CHARSET = utf8mb4 COMMENT = '寻物线索表';

-- ---------------------------------------------------------------------
-- 9. 匹配记录表（候选匹配结果）
-- ---------------------------------------------------------------------
DROP TABLE IF EXISTS `match_record`;
CREATE TABLE `match_record` (
    `id`           BIGINT      NOT NULL AUTO_INCREMENT COMMENT '匹配ID',
    `lost_post_id` BIGINT      NOT NULL COMMENT '失物记录ID',
    `found_post_id` BIGINT     NOT NULL COMMENT '招领记录ID',
    `score`        DECIMAL(5, 2) NOT NULL COMMENT '综合匹配分数（0-100）',
    `detail`       VARCHAR(1000)         DEFAULT NULL COMMENT '各维度得分与匹配原因',
    `create_time`  DATETIME    NOT NULL DEFAULT CURRENT_TIMESTAMP COMMENT '生成时间',
    PRIMARY KEY (`id`),
    UNIQUE KEY `uk_match_pair` (`lost_post_id`, `found_post_id`),
    KEY `idx_match_score` (`score`)
) ENGINE = InnoDB DEFAULT CHARSET = utf8mb4 COMMENT = '候选匹配记录表';

-- ---------------------------------------------------------------------
-- 10. 匹配测试标注表（人工标注真值，用于算法效果评估）
-- ---------------------------------------------------------------------
DROP TABLE IF EXISTS `match_ground_truth`;
CREATE TABLE `match_ground_truth` (
    `id`            BIGINT       NOT NULL AUTO_INCREMENT COMMENT '主键',
    `lost_post_id`  BIGINT       NOT NULL COMMENT '失物记录ID',
    `found_post_id` BIGINT       NOT NULL COMMENT '招领记录ID',
    `label`         TINYINT      NOT NULL DEFAULT 1 COMMENT '人工标注：1 相关 / 0 不相关',
    `remark`        VARCHAR(255)          DEFAULT NULL COMMENT '标注说明',
    PRIMARY KEY (`id`),
    UNIQUE KEY `uk_gt_pair` (`lost_post_id`, `found_post_id`)
) ENGINE = InnoDB DEFAULT CHARSET = utf8mb4 COMMENT = '匹配测试人工标注表';

-- ---------------------------------------------------------------------
-- 11. 站内通知表
-- ---------------------------------------------------------------------
DROP TABLE IF EXISTS `notification`;
CREATE TABLE `notification` (
    `id`          BIGINT       NOT NULL AUTO_INCREMENT COMMENT '通知ID',
    `user_id`     BIGINT       NOT NULL COMMENT '接收用户ID',
    `type`        VARCHAR(30)  NOT NULL COMMENT '通知类型：AUDIT 审核 / MATCH 匹配 / CLAIM 认领 / SYSTEM 系统',
    `title`       VARCHAR(100) NOT NULL COMMENT '通知标题',
    `content`     VARCHAR(500)          DEFAULT NULL COMMENT '内容摘要',
    `biz_id`      BIGINT                DEFAULT NULL COMMENT '关联业务ID',
    `is_read`     TINYINT      NOT NULL DEFAULT 0 COMMENT '阅读状态：0 未读 / 1 已读',
    `create_time` DATETIME     NOT NULL DEFAULT CURRENT_TIMESTAMP COMMENT '创建时间',
    PRIMARY KEY (`id`),
    KEY `idx_notify_user` (`user_id`, `is_read`)
) ENGINE = InnoDB DEFAULT CHARSET = utf8mb4 COMMENT = '站内通知表';

-- ---------------------------------------------------------------------
-- 12. 操作日志表
-- ---------------------------------------------------------------------
DROP TABLE IF EXISTS `operation_log`;
CREATE TABLE `operation_log` (
    `id`            BIGINT       NOT NULL AUTO_INCREMENT COMMENT '日志ID',
    `operator_id`   BIGINT                DEFAULT NULL COMMENT '操作者ID',
    `operator_name` VARCHAR(50)           DEFAULT NULL COMMENT '操作者用户名',
    `action`        VARCHAR(50)  NOT NULL COMMENT '操作类型',
    `target_type`   VARCHAR(30)           DEFAULT NULL COMMENT '业务对象类型',
    `target_id`     BIGINT                DEFAULT NULL COMMENT '业务记录ID',
    `detail`        VARCHAR(500)          DEFAULT NULL COMMENT '操作说明',
    `ip`            VARCHAR(50)           DEFAULT NULL COMMENT '来源IP',
    `create_time`   DATETIME     NOT NULL DEFAULT CURRENT_TIMESTAMP COMMENT '操作时间',
    PRIMARY KEY (`id`),
    KEY `idx_log_operator` (`operator_id`),
    KEY `idx_log_time` (`create_time`)
) ENGINE = InnoDB DEFAULT CHARSET = utf8mb4 COMMENT = '操作日志表';

-- ---------------------------------------------------------------------
-- 13. 公告表
-- ---------------------------------------------------------------------
DROP TABLE IF EXISTS `announcement`;
CREATE TABLE `announcement` (
    `id`          BIGINT       NOT NULL AUTO_INCREMENT COMMENT '公告ID',
    `title`       VARCHAR(100) NOT NULL COMMENT '公告标题',
    `content`     VARCHAR(2000)         DEFAULT NULL COMMENT '公告内容',
    `image_url`   VARCHAR(255)          DEFAULT NULL COMMENT '公告配图（广告图）访问路径，为空则只显示文字',
    `link_url`    VARCHAR(255)          DEFAULT NULL COMMENT '点击配图后的跳转链接，为空则打开公告详情',
    `admin_id`    BIGINT                DEFAULT NULL COMMENT '发布管理员ID',
    `status`      TINYINT      NOT NULL DEFAULT 1 COMMENT '状态：1 已发布 / 0 已下架',
    `create_time` DATETIME     NOT NULL DEFAULT CURRENT_TIMESTAMP COMMENT '创建时间',
    `update_time` DATETIME     NOT NULL DEFAULT CURRENT_TIMESTAMP ON UPDATE CURRENT_TIMESTAMP COMMENT '更新时间',
    PRIMARY KEY (`id`),
    KEY `idx_ann_status` (`status`, `create_time`)
) ENGINE = InnoDB DEFAULT CHARSET = utf8mb4 COMMENT = '公告表';

-- =====================================================================
--  初始化数据
-- =====================================================================

-- 初始账号：管理员 admin / admin123 ；普通用户 123456
INSERT INTO `sys_user` (`id`, `username`, `password`, `real_name`, `phone`, `email`, `role`, `status`) VALUES
(1, 'admin',  '$2a$10$MfRvzeTbcG8IrwuUQq8lfeeQgxdRTS0fci0WmW0wFjmYAJb/Cyj1u', '系统管理员', '0731-88888888', 'admin@campus.edu.cn', 'ADMIN', 1),
(2, 'wuzongyu', '$2a$10$DG5koMAUniQfALJqz51V7Olhu/utgYwCatpDvpEfV3acl.KLZwqfq', '吴宗宇', '13800001111', 'wuzongyu@campus.edu.cn', 'USER', 1),
(3, 'wenwenjie', '$2a$10$DG5koMAUniQfALJqz51V7Olhu/utgYwCatpDvpEfV3acl.KLZwqfq', '王文杰', '13800002222', 'wangwenjie@campus.edu.cn', 'USER', 1),
(4, 'caishenqi', '$2a$10$DG5koMAUniQfALJqz51V7Olhu/utgYwCatpDvpEfV3acl.KLZwqfq', '蔡沈奇', '13800003333', 'caishenqi@campus.edu.cn', 'USER', 1),
(5, 'xiexinbo',  '$2a$10$DG5koMAUniQfALJqz51V7Olhu/utgYwCatpDvpEfV3acl.KLZwqfq', '谢欣博', '13800004444', 'xiexinbo@campus.edu.cn', 'USER', 1);

-- 物品分类
INSERT INTO `item_category` (`id`, `name`, `sort`, `status`) VALUES
(1, '证件卡类', 1, 1),
(2, '电子产品', 2, 1),
(3, '书籍教材', 3, 1),
(4, '钥匙挂件', 4, 1),
(5, '水杯餐具', 5, 1),
(6, '雨伞', 6, 1),
(7, '衣物鞋帽', 7, 1),
(8, '体育用品', 8, 1),
(9, '眼镜饰品', 9, 1),
(10, '其他', 10, 1);

-- 标签库
INSERT INTO `item_tag` (`id`, `name`, `tag_group`, `sort`, `status`) VALUES
(1,  '黑色',    'COLOR',   1, 1),
(2,  '白色',    'COLOR',   2, 1),
(3,  '蓝色',    'COLOR',   3, 1),
(4,  '红色',    'COLOR',   4, 1),
(5,  '银色',    'COLOR',   5, 1),
(6,  '透明',    'COLOR',   6, 1),
(7,  '绿色',    'COLOR',   7, 1),
(8,  '灰色',    'COLOR',   8, 1),
(9,  '小米',    'BRAND',   1, 1),
(10, '华为',    'BRAND',   2, 1),
(11, '苹果',    'BRAND',   3, 1),
(12, '联想',    'BRAND',   4, 1),
(13, '罗技',    'BRAND',   5, 1),
(14, '索尼',    'BRAND',   6, 1),
(15, '图书馆',  'SCENE',   1, 1),
(16, '食堂',    'SCENE',   2, 1),
(17, '教学楼',  'SCENE',   3, 1),
(18, '宿舍楼',  'SCENE',   4, 1),
(19, '操场',    'SCENE',   5, 1),
(20, '体育馆',  'SCENE',   6, 1),
(21, '校门口',  'SCENE',   7, 1),
(22, '金属',    'FEATURE', 1, 1),
(23, '塑料',    'FEATURE', 2, 1),
(24, '皮质',    'FEATURE', 3, 1),
(25, '带挂绳',  'FEATURE', 4, 1),
(26, '有划痕',  'FEATURE', 5, 1),
(27, '有贴纸',  'FEATURE', 6, 1),
(28, '透明卡套','FEATURE', 7, 1),
(29, '保温',    'FEATURE', 8, 1),
(30, '折叠',    'FEATURE', 9, 1);

-- 物品信息（失物 LOST）
INSERT INTO `item_post` (`id`, `user_id`, `category_id`, `post_type`, `title`, `description`, `color`, `brand`, `model_no`, `place`, `occur_time`, `contact`, `secret_feature`, `status`, `claim_status`, `audit_opinion`, `view_count`, `create_time`) VALUES
(1, 2, 2, 'LOST', '黑色小米蓝牙耳机', '黑色小米蓝牙耳机一副，含充电盒。充电盒表面有一道划痕，右耳塞上贴有一枚卡通贴纸，丢失时连充电盒一起装在灰色布袋里。', '黑色', '小米', 'Redmi Buds', '图书馆三楼自习区', '2026-10-08 15:30:00', '13800001111', '右耳塞贴有卡通贴纸，充电盒左下角有划痕', 'APPROVED', 'NONE', '信息完整，审核通过', 32, '2026-10-08 16:10:00'),
(2, 3, 1, 'LOST', '校园卡丢失（姓名王文杰）', '校园卡一张，姓名王文杰，装在蓝色透明卡套里，卡套背面贴有便利贴。', '蓝色', NULL, NULL, '第二食堂一楼', '2026-10-09 12:10:00', '13800002222', '卡套背面贴有便利贴，学号尾号 2156', 'APPROVED', 'NONE', '信息完整，审核通过', 41, '2026-10-09 12:40:00'),
(3, 4, 5, 'LOST', '银色不锈钢保温杯', '银色不锈钢保温杯，容量约 500ml，杯身底部有一处凹痕，杯盖是黑色塑料材质。', '银色', NULL, NULL, '教学楼A座305教室', '2026-10-07 18:00:00', '13800003333', '杯身底部右侧有凹痕，杯盖内侧刻有名字首字母', 'APPROVED', 'NONE', '信息完整，审核通过', 25, '2026-10-07 19:20:00'),
(4, 2, 4, 'LOST', '一串钥匙丢失（含蓝色挂绳）', '一串钥匙，共 4 把，带有一个蓝色挂绳，其中一把是小锁的钥匙。', NULL, NULL, NULL, '2号宿舍楼门口', '2026-10-10 08:20:00', '13800001111', '共 4 把钥匙，含一把小锁钥匙，挂绳是蓝色', 'APPROVED', 'NONE', '信息完整，审核通过', 18, '2026-10-10 08:50:00'),
(5, 3, 3, 'LOST', '线性代数教材', '《线性代数》教材，封面有折角，内页有铅笔笔记。', NULL, NULL, NULL, '教学楼B座201', '2026-09-28 10:00:00', '13800002222', NULL, 'APPROVED', 'NONE', '信息完整，审核通过', 12, '2026-09-28 11:00:00'),
(6, 4, 6, 'LOST', '黑色雨伞丢失', '黑色长柄雨伞，伞柄为木质弯柄。', '黑色', NULL, NULL, '图书馆门口', '2026-10-11 19:30:00', '13800003333', '伞柄为木质弯柄', 'PENDING', 'NONE', NULL, 0, '2026-10-11 20:00:00'),
(7, 2, 2, 'LOST', '联想笔记本充电器', '联想笔记本原装充电器，65W，线材有轻微磨损。', NULL, '联想', '65W', '第一教学楼自习室', '2026-10-05 21:00:00', '13800001111', NULL, 'WITHDRAWN', 'NONE', NULL, 9, '2026-10-05 21:30:00'),
(8, 5, 9, 'LOST', '黑框近视眼镜', '黑色细框近视眼镜，度数约 400 度，配灰色眼镜盒。', '黑色', NULL, NULL, '东区操场看台', '2026-10-06 17:00:00', '13800004444', '镜腿内侧印有度数标记 400', 'APPROVED', 'NONE', '信息完整，审核通过', 15, '2026-10-06 17:40:00'),
(9, 3, 6, 'LOST', '蓝色折叠伞丢失', '蓝色三折折叠伞，伞面印有校徽图案。', '蓝色', NULL, NULL, '第三教学楼', '2026-10-09 18:00:00', '13800002222', '伞面印有校徽图案', 'APPROVED', 'NONE', '信息完整，审核通过', 11, '2026-10-09 18:30:00');

-- 物品信息（招领 FOUND）
INSERT INTO `item_post` (`id`, `user_id`, `category_id`, `post_type`, `title`, `description`, `color`, `brand`, `model_no`, `place`, `occur_time`, `contact`, `secret_feature`, `status`, `claim_status`, `audit_opinion`, `view_count`, `create_time`) VALUES
(10, 3, 2, 'FOUND', '捡到黑色小米蓝牙耳机', '在图书馆三楼自习区捡到黑色小米蓝牙耳机一副，含充电盒，充电盒表面有划痕。', '黑色', '小米', 'Redmi Buds', '图书馆三楼自习区', '2026-10-08 17:40:00', '13800002222', '右耳塞贴有一枚卡通贴纸', 'APPROVED', 'NONE', '信息完整，审核通过', 46, '2026-10-08 18:00:00'),
(11, 1, 1, 'FOUND', '拾到校园卡一张（蓝色卡套）', '在第二食堂一楼拾到校园卡一张，装在蓝色透明卡套内，卡套背面贴有便利贴。', '蓝色', NULL, NULL, '第二食堂一楼', '2026-10-09 13:00:00', '0731-88888888', '卡套背面贴有便利贴', 'APPROVED', 'CLAIMED', '信息完整，审核通过', 38, '2026-10-09 13:20:00'),
(12, 2, 5, 'FOUND', '捡到银色保温杯', '在教室课桌里捡到银色不锈钢保温杯一个，杯身底部有凹痕，杯盖为黑色。', '银色', NULL, NULL, '教学楼A座', '2026-10-09 09:00:00', '13800001111', '杯身底部右侧有凹痕', 'APPROVED', 'NONE', '信息完整，审核通过', 29, '2026-10-09 09:30:00'),
(13, 4, 4, 'FOUND', '捡到钥匙一串', '在宿舍楼门口捡到钥匙一串，共 4 把，带有蓝色挂绳。', NULL, NULL, NULL, '2号宿舍楼', '2026-10-10 09:00:00', '13800003333', '共 4 把，含一把小锁钥匙', 'APPROVED', 'NONE', '信息完整，审核通过', 21, '2026-10-10 09:20:00'),
(14, 3, 3, 'FOUND', '捡到高等数学教材', '在教学楼捡到《高等数学》教材一本，扉页写有名字。', NULL, NULL, NULL, '教学楼C座', '2026-10-11 14:00:00', '13800002222', '扉页写有名字', 'APPROVED', 'PENDING', '信息完整，审核通过', 17, '2026-10-11 14:30:00'),
(15, 2, 6, 'FOUND', '捡到黑色雨伞', '在图书馆门口捡到黑色长柄雨伞一把。', '黑色', NULL, NULL, '图书馆门口', '2026-10-08 20:00:00', '13800001111', '伞柄为木质弯柄', 'APPROVED', 'NONE', '信息完整，审核通过', 23, '2026-10-08 20:20:00'),
(16, 4, 2, 'FOUND', '捡到黑色无线耳机', '在图书馆捡到黑色无线耳机充电盒一个，品牌为华为。', '黑色', '华为', NULL, '图书馆三楼', '2026-10-08 16:00:00', '13800003333', '充电盒背面印有品牌标识', 'APPROVED', 'NONE', '信息完整，审核通过', 19, '2026-10-08 16:30:00'),
(17, 5, 9, 'FOUND', '捡到黑框眼镜一副', '在东区操场看台捡到黑色边框眼镜一副，配灰色眼镜盒。', '黑色', NULL, NULL, '东区操场看台', '2026-10-06 19:00:00', '13800004444', '镜腿内侧印有度数标记', 'APPROVED', 'NONE', '信息完整，审核通过', 13, '2026-10-06 19:30:00'),
(18, 2, 6, 'FOUND', '捡到蓝色折叠伞', '在第三教学楼捡到蓝色三折折叠伞一把，伞面印有校徽图案。', '蓝色', NULL, NULL, '第三教学楼', '2026-10-09 20:00:00', '13800001111', '伞面印有校徽图案', 'CLOSED', 'FINISHED', '信息完整，审核通过', 27, '2026-10-09 20:20:00'),
(19, 3, 10, 'FOUND', '捡到透明塑料水杯', '在体育馆捡到透明塑料水杯一个。', '透明', NULL, NULL, '体育馆', '2026-10-12 15:00:00', '13800002222', NULL, 'PENDING', 'NONE', NULL, 0, '2026-10-12 15:30:00'),
(20, 4, 8, 'FOUND', '捡到羽毛球拍一支', '在体育馆捡到黑色羽毛球拍一支，拍柄缠有白色手胶。', '黑色', NULL, NULL, '体育馆', '2026-10-05 16:00:00', '13800003333', '拍柄缠有白色手胶', 'APPROVED', 'NONE', '信息完整，审核通过', 8, '2026-10-05 16:30:00');

-- 记录与标签关联（标签是本项目的核心匹配依据）
INSERT INTO `item_tag_rel` (`post_id`, `tag_id`) VALUES
-- 失物
(1, 1), (1, 9), (1, 15), (1, 26), (1, 27),
(2, 3), (2, 16), (2, 28),
(3, 5), (3, 17), (3, 22), (3, 29),
(4, 18), (4, 22), (4, 25),
(5, 17),
(6, 1), (6, 15),
(7, 9), (7, 12),
(8, 1), (8, 19),
(9, 3), (9, 30),
-- 招领
(10, 1), (10, 9), (10, 15), (10, 26), (10, 27),
(11, 3), (11, 16), (11, 28),
(12, 5), (12, 17), (12, 22), (12, 29),
(13, 18), (13, 22), (13, 25),
(14, 17),
(15, 1), (15, 15),
(16, 1), (16, 10), (16, 15),
(17, 1), (17, 19),
(18, 3), (18, 30),
(19, 6), (19, 20),
(20, 1), (20, 20), (20, 23);

-- 认领申请
INSERT INTO `claim_application` (`id`, `post_id`, `applicant_id`, `verify_desc`, `contact`, `status`, `audit_opinion`, `auditor_id`, `create_time`, `audit_time`) VALUES
(1, 11, 3, '这张卡是我的，姓名王文杰，卡套背面贴有一张便利贴，学号尾号是 2156。', '13800002222', 'APPROVED', '核验信息与发布者保留的特征一致，同意认领，请携带学生证到信息楼一楼服务台交接。', 1, '2026-10-09 15:00:00', '2026-10-09 16:20:00'),
(2, 14, 2, '这本教材可能是我的，扉页上写的是我的名字，书里还有我做的笔记。', '13800001111', 'PENDING', NULL, NULL, '2026-10-11 16:00:00', NULL),
(3, 18, 3, '蓝色折叠伞是我的，伞面印有校徽，伞骨有一处小损伤。', '13800002222', 'FINISHED', '核验一致，已完成交接归还。', 1, '2026-10-10 09:00:00', '2026-10-10 15:00:00'),
(4, 15, 5, '这把黑色雨伞应该是我的。', '13800004444', 'REJECTED', '申请人无法提供伞柄等关键特征描述，核验不通过，暂不认定为同一物品。', 1, '2026-10-09 10:00:00', '2026-10-09 11:30:00'),
(5, 16, 3, '耳机是我的。', '13800002222', 'CANCELED', NULL, NULL, '2026-10-09 09:00:00', NULL);

-- 寻物线索
INSERT INTO `clue_record` (`id`, `post_id`, `user_id`, `content`, `contact`, `create_time`) VALUES
(1, 1, 5, '10 月 8 日下午我在图书馆三楼靠窗第三排看到一个灰色布袋，好像里面装了充电盒，可以问问值班老师。', '13800004444', '2026-10-09 08:30:00'),
(2, 4, 3, '10 月 10 日早上我在 2 号宿舍楼门口看到一串钥匙，已经被宿舍管理员收走了，建议去值班室问问。', '13800002222', '2026-10-10 10:00:00');

-- 匹配测试人工标注（用于算法效果评估，覆盖高匹配、低匹配、冲突与缺失场景）
INSERT INTO `match_ground_truth` (`lost_post_id`, `found_post_id`, `label`, `remark`) VALUES
(1, 10, 1, '高匹配：类别、地点、时间、标签与描述基本一致'),
(2, 11, 1, '高匹配：校园卡特征与卡套细节一致'),
(3, 12, 1, '高匹配：保温杯特征一致，拾获时间相隔约 1.6 天'),
(4, 13, 1, '中高匹配：钥匙串数量与挂绳一致，颜色/品牌字段缺失'),
(8, 17, 1, '高匹配：眼镜款式、地点、时间接近'),
(5, 14, 0, '低匹配：类别相同但物品不同，时间相隔 13 天、地点不同楼栋'),
(1, 15, 0, '低匹配：类别不兼容（耳机 vs 雨伞），仅颜色与场景相近'),
(1, 16, 0, '属性冲突：同为黑色耳机，但品牌不同（小米 vs 华为），应为不同物品'),
(2, 10, 0, '低匹配：类别完全不同（证件 vs 电子产品）'),
(3, 13, 0, '低匹配：类别不兼容（水杯 vs 钥匙）'),
(5, 12, 0, '低匹配：类别不兼容（书籍 vs 水杯）');

-- 候选匹配结果
-- 说明：以下数据由匹配算法对上面已经审核通过（APPROVED）的失物/招领记录
--       真实计算得出，仅保留综合得分 ≥ 阈值 60 的匹配对，用于演示
--       「候选匹配推荐」与「历史匹配记录」功能，并让数据统计中的匹配数为非零。
INSERT INTO `match_record` (`lost_post_id`, `found_post_id`, `score`, `detail`) VALUES
(1, 10, 91.40, '总分91.40（类别100.0/地点100.0/时间100.0/描述57.0/属性100.0；文字28.3/标签100.0）；共同标签：黑色、小米、图书馆、有划痕、有贴纸'),
(2, 11, 90.06, '总分90.06（类别100.0/地点100.0/时间100.0/描述70.9/属性72.5；文字51.5/标签100.0）；共同标签：食堂、蓝色、透明卡套'),
(3, 12, 77.08, '总分77.08（类别100.0/地点85.0/时间60.0/描述61.0/属性72.5；文字35.0/标签100.0）；共同标签：金属、教学楼、银色、保温'),
(4, 13, 80.40, '总分80.40（类别100.0/地点85.0/时间100.0/描述54.5/属性50.0；文字24.1/标签100.0）；共同标签：金属、宿舍楼、带挂绳'),
(8, 17, 86.68, '总分86.68（类别100.0/地点100.0/时间100.0/描述54.0/属性72.5；文字23.3/标签100.0）；共同标签：黑色、操场');

-- 站内通知
INSERT INTO `notification` (`user_id`, `type`, `title`, `content`, `biz_id`, `is_read`, `create_time`) VALUES
(2, 'AUDIT', '您的失物信息已通过审核', '您发布的「黑色小米蓝牙耳机」已通过审核，现已进入公开列表并参与候选匹配。', 1, 1, '2026-10-08 16:20:00'),
(2, 'MATCH', '发现 1 条高相似候选记录', '系统为「黑色小米蓝牙耳机」推荐了一条匹配度很高的招领记录，点击查看详情。', 10, 0, '2026-10-08 18:05:00'),
(3, 'CLAIM', '您提交的认领申请已通过', '您对招领记录「拾到校园卡一张（蓝色卡套）」的认领申请已通过审核，请尽快完成交接。', 11, 0, '2026-10-09 16:20:00'),
(3, 'AUDIT', '您的失物信息已通过审核', '您发布的「校园卡丢失（姓名王文杰）」已通过审核。', 2, 1, '2026-10-09 12:50:00'),
(4, 'SYSTEM', '欢迎使用校园失物招领平台', '发布信息时请尽量完善物品标签与特征描述，标签越完整，匹配推荐越准确。', NULL, 0, '2026-10-01 09:00:00');

-- 操作日志
INSERT INTO `operation_log` (`operator_id`, `operator_name`, `action`, `target_type`, `target_id`, `detail`, `ip`, `create_time`) VALUES
(1, 'admin', 'AUDIT_PASS', 'ITEM_POST', 1, '审核通过失物信息「黑色小米蓝牙耳机」', '127.0.0.1', '2026-10-08 16:20:00'),
(1, 'admin', 'AUDIT_PASS', 'ITEM_POST', 10, '审核通过招领信息「捡到黑色小米蓝牙耳机」', '127.0.0.1', '2026-10-08 18:02:00'),
(1, 'admin', 'CLAIM_APPROVE', 'CLAIM', 1, '通过认领申请（记录 11）', '127.0.0.1', '2026-10-09 16:20:00'),
(1, 'admin', 'CLAIM_REJECT', 'CLAIM', 4, '驳回认领申请（记录 15），核验信息不足', '127.0.0.1', '2026-10-09 11:30:00'),
(1, 'admin', 'CLAIM_FINISH', 'CLAIM', 3, '确认归还完成（记录 18）', '127.0.0.1', '2026-10-10 15:00:00');

-- 公告
INSERT INTO `announcement` (`id`, `title`, `content`, `admin_id`, `status`, `create_time`) VALUES
(1, '关于校园失物招领平台试运行的通知', '校园失物招领平台现已开放试运行。请在发布失物或招领信息时，尽量完整填写物品类别、颜色、品牌、地点、时间以及物品标签，以便系统进行特征匹配推荐。认领物品时需提供能够证明归属的核验信息，经审核并完成交接后方可领取。', 1, 1, '2026-10-01 09:00:00'),
(2, '认领核验注意事项', '为避免误领，发布者可保留部分不公开的特殊特征作为核验依据。认领人提交申请时请如实描述该特征，核验不一致的申请将被驳回。请勿在公开描述中填写完整学号、身份证号等敏感信息。', 1, 1, '2026-10-06 10:00:00'),
(3, '关于图书馆失物集中清理的通知', '本学期图书馆将每月对滞留物品进行集中清理，清理前 3 天会在平台公告。请有物品遗失的同学及时在平台发布失物信息或查看招领列表。', 1, 1, '2026-10-10 15:00:00');

SET FOREIGN_KEY_CHECKS = 1;

-- =====================================================================
--  初始化完成
--  管理员账号：admin / admin123
--  普通用户：wuzongyu / wenwenjie / caishenqi / xiexinbo ，密码均为 123456
-- =====================================================================
