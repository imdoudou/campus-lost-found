package com.campus.lostfound.algorithm;

import lombok.Data;

import java.util.ArrayList;
import java.util.List;

/**
 * 单次匹配的评分结果（可解释：保留各维度得分与匹配原因）
 */
@Data
public class MatchScore {

    /** 综合得分 S = 0.25C + 0.20P + 0.20T + 0.20D + 0.15A */
    private double total;

    /** 类别匹配度 C */
    private double categoryScore;

    /** 地点相似度 P */
    private double placeScore;

    /** 时间接近程度 T */
    private double timeScore;

    /** 描述相似度 D（文字关键词与标签的加权组合） */
    private double descScore;

    /** 辅助特征匹配度 A */
    private double attrScore;

    /** D 中的文字关键词相似度分量 */
    private double textScore;

    /** D 中的标签相似度分量（本项目的创新点） */
    private double tagScore;

    /** 是否存在关键属性冲突（颜色或品牌互相矛盾） */
    private boolean conflict;

    /** 命中的共同标签 */
    private List<String> commonTags = new ArrayList<>();

    /** 匹配原因说明 */
    private List<String> reasons = new ArrayList<>();

    void addReason(String reason) {
        this.reasons.add(reason);
    }
}
