package com.campus.lostfound.entity;

import com.baomidou.mybatisplus.annotation.IdType;
import com.baomidou.mybatisplus.annotation.TableId;
import com.baomidou.mybatisplus.annotation.TableName;
import lombok.Data;

import java.time.LocalDateTime;

/**
 * 操作日志实体：记录关键管理操作
 */
@Data
@TableName("operation_log")
public class OperationLog {

    @TableId(type = IdType.AUTO)
    private Long id;

    private Long operatorId;

    private String operatorName;

    /** 操作类型，例如 AUDIT_PASS / CLAIM_APPROVE */
    private String action;

    /** 业务对象类型，例如 ITEM_POST / CLAIM */
    private String targetType;

    private Long targetId;

    private String detail;

    private String ip;

    private LocalDateTime createTime;
}
