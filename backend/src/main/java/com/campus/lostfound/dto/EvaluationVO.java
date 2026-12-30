package com.campus.lostfound.dto;

import lombok.Data;

import java.util.ArrayList;
import java.util.List;

/**
 * 匹配效果评估结果（对应报告中的匹配效果评估：准确率、召回情况、Top-3 命中率）
 */
@Data
public class EvaluationVO {

    /** 使用的判定阈值 */
    private int threshold;

    /** 人工标注的候选对总数 */
    private int totalPairs;

    /** 标注为“相关”的对数 */
    private int positivePairs;

    /** 预测为相关且实际相关（TP） */
    private int truePositive;

    /** 预测为相关但实际不相关（FP） */
    private int falsePositive;

    /** 实际相关但未被选出（FN） */
    private int falseNegative;

    /** 预测为不相关且实际不相关（TN） */
    private int trueNegative;

    /** 准确率 (TP+TN)/总数 */
    private double accuracy;

    /** 精确率 TP/(TP+FP) */
    private double precision;

    /** 召回率 TP/(TP+FN) */
    private double recall;

    /** F1 值 */
    private double f1;

    /** Top-3 候选中包含标注相关记录的对数 */
    private int top3Hit;

    /** Top-3 命中率 */
    private double top3HitRate;

    /** 明细 */
    private List<EvalRow> rows = new ArrayList<>();

    @Data
    public static class EvalRow {
        private Long lostPostId;
        private Long foundPostId;
        /** 人工标注：1 相关 / 0 不相关 */
        private Integer label;
        /** 算法得分 */
        private Double score;
        /** 是否被判定为候选（得分 >= 阈值） */
        private Boolean predictedPositive;
        /** 预测是否与标注一致 */
        private Boolean correct;
        /** 标注说明 */
        private String remark;
    }
}
