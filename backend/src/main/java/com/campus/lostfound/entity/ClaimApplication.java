package com.campus.lostfound.entity;

import com.baomidou.mybatisplus.annotation.IdType;
import com.baomidou.mybatisplus.annotation.TableId;
import com.baomidou.mybatisplus.annotation.TableName;
import lombok.Data;

import java.time.LocalDateTime;

/**
 * 认领申请实体（只关联招领记录）
 */
@Data
@TableName("claim_application")
public class ClaimApplication {

    @TableId(type = IdType.AUTO)
    private Long id;

    /** 招领记录ID */
    private Long postId;

    /** 申请人ID */
    private Long applicantId;

    /** 核验描述 */
    private String verifyDesc;

    /** 申请人联系方式 */
    private String contact;

    /** 申请状态 */
    private String status;

    /** 审核意见 */
    private String auditOpinion;

    /** 审核人ID */
    private Long auditorId;

    private LocalDateTime createTime;

    private LocalDateTime auditTime;
}
