package com.campus.lostfound.entity;

import com.baomidou.mybatisplus.annotation.IdType;
import com.baomidou.mybatisplus.annotation.TableId;
import com.baomidou.mybatisplus.annotation.TableName;
import lombok.Data;

import java.math.BigDecimal;
import java.time.LocalDateTime;

/**
 * 候选匹配记录实体
 */
@Data
@TableName("match_record")
public class MatchRecord {

    @TableId(type = IdType.AUTO)
    private Long id;

    /** 失物记录ID */
    private Long lostPostId;

    /** 招领记录ID */
    private Long foundPostId;

    /** 综合匹配分数 */
    private BigDecimal score;

    /** 各维度得分与匹配原因（文本） */
    private String detail;

    private LocalDateTime createTime;
}
