package com.campus.lostfound.dto;

import lombok.Data;

import java.time.LocalDateTime;

/**
 * 物品信息查询参数（信息搜索与筛选模块）
 */
@Data
public class PostQueryDTO {

    /** 页码，从 1 开始 */
    private Integer page = 1;

    /** 每页条数 */
    private Integer size = 10;

    /** 信息类型：LOST 失物 / FOUND 招领，为空表示全部 */
    private String postType;

    /** 物品分类 */
    private Long categoryId;

    /** 关键词（匹配名称、描述、地点） */
    private String keyword;

    /** 地点 */
    private String place;

    /** 标签ID（创新点：按标签筛选） */
    private Long tagId;

    /** 时间范围（按丢失/拾获时间） */
    private LocalDateTime startTime;

    private LocalDateTime endTime;

    /** 业务状态，为空时默认只查询已通过审核的记录 */
    private String status;

    /** 发布者ID */
    private Long userId;

    /** 排序方式：newest 最新发布 / oldest 最早发布 / occur 按发生时间 / hot 按浏览量 */
    private String orderBy = "newest";

    /** 仅查询有效记录（已审核且未关闭/未撤回），默认 true */
    private Boolean onlyValid = Boolean.TRUE;
}
