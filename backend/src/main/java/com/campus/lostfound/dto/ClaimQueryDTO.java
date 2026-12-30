package com.campus.lostfound.dto;

import lombok.Data;

/**
 * 认领申请查询参数
 */
@Data
public class ClaimQueryDTO {

    private Integer page = 1;
    private Integer size = 10;

    /** 申请状态 */
    private String status;

    /** 申请人ID */
    private Long applicantId;

    /** 招领记录发布者ID（招领发布者查看别人对自己记录的申请） */
    private Long publisherId;

    /** 招领记录ID */
    private Long postId;

    /** 招领记录标题关键词 */
    private String keyword;
}
