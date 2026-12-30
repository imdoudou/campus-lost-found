package com.campus.lostfound.entity;

import com.baomidou.mybatisplus.annotation.IdType;
import com.baomidou.mybatisplus.annotation.TableId;
import com.baomidou.mybatisplus.annotation.TableName;
import lombok.Data;

/**
 * 匹配测试人工标注实体（用于算法效果评估）
 */
@Data
@TableName("match_ground_truth")
public class MatchGroundTruth {

    @TableId(type = IdType.AUTO)
    private Long id;

    private Long lostPostId;

    private Long foundPostId;

    /** 人工标注：1 相关 / 0 不相关 */
    private Integer label;

    private String remark;
}
