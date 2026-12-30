package com.campus.lostfound.entity;

import com.baomidou.mybatisplus.annotation.IdType;
import com.baomidou.mybatisplus.annotation.TableId;
import com.baomidou.mybatisplus.annotation.TableName;
import lombok.Data;

import java.time.LocalDateTime;

/**
 * 寻物线索实体（针对失物记录）
 */
@Data
@TableName("clue_record")
public class ClueRecord {

    @TableId(type = IdType.AUTO)
    private Long id;

    /** 失物记录ID */
    private Long postId;

    /** 提供线索的用户ID */
    private Long userId;

    /** 线索内容 */
    private String content;

    private String contact;

    private LocalDateTime createTime;
}
