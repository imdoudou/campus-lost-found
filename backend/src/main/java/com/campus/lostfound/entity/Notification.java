package com.campus.lostfound.entity;

import com.baomidou.mybatisplus.annotation.IdType;
import com.baomidou.mybatisplus.annotation.TableId;
import com.baomidou.mybatisplus.annotation.TableName;
import lombok.Data;

import java.time.LocalDateTime;

/**
 * 站内通知实体
 */
@Data
@TableName("notification")
public class Notification {

    @TableId(type = IdType.AUTO)
    private Long id;

    /** 接收用户ID */
    private Long userId;

    /** 通知类型：AUDIT / MATCH / CLAIM / SYSTEM */
    private String type;

    private String title;

    private String content;

    /** 关联业务ID */
    private Long bizId;

    /** 阅读状态：0 未读 / 1 已读 */
    private Integer isRead;

    private LocalDateTime createTime;
}
