package com.campus.lostfound.dto;

import lombok.Data;

import java.time.LocalDateTime;

/**
 * 认领申请展示对象
 */
@Data
public class ClaimVO {

    private Long id;
    private Long postId;

    /** 关联招领记录标题 */
    private String postTitle;
    private String postType;

    /** 招领记录发布者ID（用于判断当前用户是否有权审核） */
    private Long postPublisherId;

    private Long applicantId;
    private String applicantName;

    /** 核验描述：仅申请人本人、招领发布者与管理员可见 */
    private String verifyDesc;

    private String contact;
    private String status;
    private String auditOpinion;
    private Long auditorId;
    private String auditorName;
    private LocalDateTime createTime;
    private LocalDateTime auditTime;
}
