package com.campus.lostfound.dto;

import lombok.Data;

import java.time.LocalDateTime;
import java.util.ArrayList;
import java.util.List;

/**
 * 物品信息展示对象（含分类名称、发布者、标签与图片）
 */
@Data
public class PostVO {

    private Long id;
    private Long userId;
    private Long categoryId;
    private String postType;
    private String title;
    private String description;
    private String color;
    private String brand;
    private String modelNo;
    private String place;
    private LocalDateTime occurTime;

    /** 联系方式：仅发布者本人与管理员可见，其它场景返回掩码 */
    private String contact;

    /** 核验特征：仅发布者本人与管理员可见 */
    private String secretFeature;

    private String status;
    private String claimStatus;
    private String auditOpinion;
    private Integer viewCount;
    private LocalDateTime createTime;
    private LocalDateTime updateTime;

    /** 以下为关联查询字段 */
    private String categoryName;
    private String publisherName;
    private String publisherUsername;

    /** 标签（核心匹配依据） */
    private List<TagVO> tags = new ArrayList<>();

    /** 图片访问路径 */
    private List<String> images = new ArrayList<>();

    /** 当前登录用户是否可查看私密信息（本人或管理员） */
    private Boolean ownerView = Boolean.FALSE;

    /** 是否已被当前用户申请过认领 */
    private Boolean myApplied = Boolean.FALSE;
}
