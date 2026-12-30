package com.campus.lostfound.dto;

import lombok.Data;

import java.util.ArrayList;
import java.util.List;

/**
 * 候选匹配结果展示对象（可解释匹配：分数 + 各维度得分 + 匹配原因）
 */
@Data
public class MatchResultVO {

    /** 当前记录ID */
    private Long sourcePostId;

    /** 候选记录（另一类型的有效记录） */
    private PostVO candidate;

    /** 综合匹配分数（0-100） */
    private Double score;

    /** 类别匹配度 C */
    private Double categoryScore;

    /** 地点相似度 P */
    private Double placeScore;

    /** 时间接近程度 T */
    private Double timeScore;

    /** 描述与标签相似度 D */
    private Double descScore;

    /** 辅助特征匹配度 A */
    private Double attrScore;

    /** 文本关键词相似度（D 的组成部分） */
    private Double textScore;

    /** 标签相似度（D 的组成部分，本项目创新点） */
    private Double tagScore;

    /** 命中的共同标签名称 */
    private List<String> commonTags = new ArrayList<>();

    /** 匹配原因说明 */
    private List<String> reasons = new ArrayList<>();

    /** 是否触发关键属性冲突惩罚 */
    private Boolean conflict = Boolean.FALSE;
}
