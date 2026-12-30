package com.campus.lostfound.entity;

import com.baomidou.mybatisplus.annotation.IdType;
import com.baomidou.mybatisplus.annotation.TableId;
import com.baomidou.mybatisplus.annotation.TableName;
import lombok.Data;

import java.time.LocalDateTime;

/**
 * 物品信息实体（失物 LOST 与招领 FOUND 统一存储）
 */
@Data
@TableName("item_post")
public class ItemPost {

    @TableId(type = IdType.AUTO)
    private Long id;

    /** 发布者ID */
    private Long userId;

    /** 物品分类ID */
    private Long categoryId;

    /** 信息类型：LOST 失物 / FOUND 招领 */
    private String postType;

    /** 物品名称 */
    private String title;

    /** 外观特征与文字描述 */
    private String description;

    /** 颜色 */
    private String color;

    /** 品牌 */
    private String brand;

    /** 型号 */
    private String modelNo;

    /** 丢失/拾获地点 */
    private String place;

    /** 丢失/拾获时间 */
    private LocalDateTime occurTime;

    /** 联系方式（仅本人与管理员可见） */
    private String contact;

    /** 不公开的核验特征 */
    private String secretFeature;

    /** 业务状态 */
    private String status;

    /** 认领状态 */
    private String claimStatus;

    /** 审核意见 */
    private String auditOpinion;

    /** 浏览次数 */
    private Integer viewCount;

    private LocalDateTime createTime;

    private LocalDateTime updateTime;
}
