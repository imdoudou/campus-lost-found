package com.campus.lostfound.algorithm;

import com.campus.lostfound.config.CampusProperties;
import org.springframework.stereotype.Component;

import java.time.Duration;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Set;

/**
 * 物品特征匹配算法引擎（本项目的核心算法）
 * <p>
 * 综合匹配得分：
 * <pre>
 *     S(L, F) = 0.25C + 0.20P + 0.20T + 0.20D + 0.15A
 * </pre>
 * 其中各维度分值均归一化到 0-100：
 * <ul>
 *     <li>C：物品类别匹配度；</li>
 *     <li>P：地点相似度；</li>
 *     <li>T：丢失与拾获时间的接近程度；</li>
 *     <li>D：文字描述的关键词相似度与标签相似度的加权组合（标签为本项目创新点）；</li>
 *     <li>A：颜色、品牌、型号等辅助特征的匹配度。</li>
 * </ul>
 * 权重来自配置项 campus.match.weight-*，属于初始设计参数，可在测试阶段调整。
 * <p>
 * 设计要点：
 * <ol>
 *     <li>字段缺失与属性冲突区别处理：缺失按“降权”处理，冲突按“否定”处理，并可对总分施加惩罚；</li>
 *     <li>关键词集合为空时不返回虚高分数，避免除零与无意义的高相似度；</li>
 *     <li>每个维度都记录可读的匹配原因，便于用户理解推荐依据。</li>
 * </ol>
 */
@Component
public class MatchEngine {

    /** 辅助属性字段缺失时的得分：既不给满分（未知不等于一致），也不给零分（未知不等于冲突） */
    private static final double MISSING_FIELD_SCORE = 50D;

    /** 关键属性冲突时对综合得分的惩罚系数 */
    private static final double CONFLICT_PENALTY = 0.75D;

    /** 描述维度中标签相似度所占的比重，其余为文字关键词相似度 */
    private static final double TAG_WEIGHT_IN_DESC = 0.40D;

    /** 事先定义的兼容类别（分类名组合，顺序无关） */
    private static final Set<String> COMPATIBLE_CATEGORIES = Set.of(
            "电子产品|其他",
            "证件卡类|其他",
            "书籍教材|其他",
            "钥匙挂件|其他",
            "水杯餐具|其他",
            "雨伞|其他",
            "衣物鞋帽|体育用品"
    );

    /** 地点被视为“同一区域”的最小公共前缀长度，例如“图书馆一楼”与“图书馆三楼” */
    private static final int SAME_AREA_PREFIX = 3;

    private final CampusProperties properties;

    public MatchEngine(CampusProperties properties) {
        this.properties = properties;
    }

    /**
     * 计算两条记录的综合匹配得分
     *
     * @param source    当前记录
     * @param candidate 候选记录（类型必须与 source 不同）
     */
    public MatchScore score(MatchItem source, MatchItem candidate) {
        MatchScore result = new MatchScore();

        result.setCategoryScore(categoryScore(source, candidate, result));
        result.setPlaceScore(placeScore(source, candidate, result));
        result.setTimeScore(timeScore(source, candidate, result));

        double[] desc = descScore(source, candidate, result);
        result.setTextScore(desc[0]);
        result.setTagScore(desc[1]);
        result.setDescScore(desc[2]);

        result.setAttrScore(attrScore(source, candidate, result));

        CampusProperties.Match cfg = properties.getMatch();
        double total = cfg.getWeightCategory() * result.getCategoryScore()
                + cfg.getWeightPlace() * result.getPlaceScore()
                + cfg.getWeightTime() * result.getTimeScore()
                + cfg.getWeightDesc() * result.getDescScore()
                + cfg.getWeightAttr() * result.getAttrScore();

        if (result.isConflict()) {
            total = total * CONFLICT_PENALTY;
            result.addReason("关键属性互相冲突，综合得分已按 " + (int) (CONFLICT_PENALTY * 100) + "% 降权");
        }
        result.setTotal(round(clamp(total)));
        return result;
    }

    // ------------------------------------------------------------------
    // C：类别匹配
    // ------------------------------------------------------------------
    private double categoryScore(MatchItem a, MatchItem b, MatchScore result) {
        if (a.getCategoryId() != null && a.getCategoryId().equals(b.getCategoryId())) {
            result.addReason("类别一致（" + safe(a.getCategoryName()) + "）");
            return 100D;
        }
        String na = safe(a.getCategoryName());
        String nb = safe(b.getCategoryName());
        if (na.isEmpty() || nb.isEmpty()) {
            return 60D;
        }
        if ("其他".equals(na) || "其他".equals(nb)) {
            result.addReason("类别相近（其中一方归入“其他”分类）");
            return 60D;
        }
        if (COMPATIBLE_CATEGORIES.contains(pairKey(na, nb))) {
            result.addReason("类别相近（" + na + " 与 " + nb + "）");
            return 60D;
        }
        result.addReason("类别不同（" + na + " / " + nb + "）");
        return 20D;
    }

    // ------------------------------------------------------------------
    // P：地点相似度
    // ------------------------------------------------------------------
    private double placeScore(MatchItem a, MatchItem b, MatchScore result) {
        String pa = simplifyPlace(a.getPlace());
        String pb = simplifyPlace(b.getPlace());
        if (pa.isEmpty() || pb.isEmpty()) {
            result.addReason("地点信息缺失，已降权处理");
            return MISSING_FIELD_SCORE;
        }
        if (pa.equals(pb)) {
            result.addReason("地点相同（" + a.getPlace() + "）");
            return 100D;
        }
        if (pa.contains(pb) || pb.contains(pa)) {
            result.addReason("地点接近（" + a.getPlace() + " / " + b.getPlace() + "）");
            return 85D;
        }
        if (commonPrefixLength(pa, pb) >= SAME_AREA_PREFIX) {
            result.addReason("位于同一区域（" + a.getPlace() + " / " + b.getPlace() + "）");
            return 60D;
        }
        result.addReason("地点不同（" + a.getPlace() + " / " + b.getPlace() + "）");
        return 20D;
    }

    // ------------------------------------------------------------------
    // T：时间接近程度
    // ------------------------------------------------------------------
    private double timeScore(MatchItem a, MatchItem b, MatchScore result) {
        if (a.getOccurTime() == null || b.getOccurTime() == null) {
            result.addReason("时间信息缺失，已降权处理");
            return 45D;
        }
        long hours = Math.abs(Duration.between(a.getOccurTime(), b.getOccurTime()).toHours());
        if (hours <= 6) {
            result.addReason("时间非常接近（相差约 " + hours + " 小时）");
            return 100D;
        }
        if (hours <= 24) {
            result.addReason("时间接近（相差约 " + hours + " 小时）");
            return 85D;
        }
        if (hours <= 72) {
            result.addReason("时间较接近（相差约 " + (hours / 24) + " 天）");
            return 60D;
        }
        if (hours <= 168) {
            result.addReason("时间间隔约 " + (hours / 24) + " 天");
            return 35D;
        }
        if (hours <= 336) {
            result.addReason("时间间隔约 " + (hours / 24) + " 天");
            return 15D;
        }
        result.addReason("时间间隔过大（超过 14 天）");
        return 0D;
    }

    // ------------------------------------------------------------------
    // D：描述相似度（文字关键词 + 标签）
    // ------------------------------------------------------------------
    private double[] descScore(MatchItem a, MatchItem b, MatchScore result) {
        Set<String> keywordsA = KeywordExtractor.extract(a.getTitle(), a.getDescription());
        Set<String> keywordsB = KeywordExtractor.extract(b.getTitle(), b.getDescription());
        double textScore = KeywordExtractor.jaccard(keywordsA, keywordsB);

        Set<String> tagsA = new LinkedHashSet<>(a.getTags());
        Set<String> tagsB = new LinkedHashSet<>(b.getTags());
        tagsA.removeIf(t -> t == null || t.isBlank());
        tagsB.removeIf(t -> t == null || t.isBlank());
        boolean hasTags = !tagsA.isEmpty() && !tagsB.isEmpty();
        double tagScore = hasTags ? KeywordExtractor.jaccard(tagsA, tagsB) : 0D;

        List<String> commonTags = KeywordExtractor.intersect(tagsA, tagsB);
        result.setCommonTags(commonTags);

        boolean hasText = !keywordsA.isEmpty() && !keywordsB.isEmpty();
        double combined;
        if (hasText && hasTags) {
            combined = (1 - TAG_WEIGHT_IN_DESC) * textScore + TAG_WEIGHT_IN_DESC * tagScore;
        } else if (hasText) {
            combined = textScore;
        } else if (hasTags) {
            combined = tagScore;
        } else {
            combined = 0D;
        }

        if (!commonTags.isEmpty()) {
            String shown = commonTags.size() > 5
                    ? String.join("、", commonTags.subList(0, 5)) + " 等"
                    : String.join("、", commonTags);
            result.addReason("标签重合 " + commonTags.size() + " 个：" + shown);
        }
        if (hasTags && tagScore >= 50) {
            result.addReason("标签相似度较高（" + (int) Math.round(tagScore) + "%）");
        }
        if (hasText && textScore >= 40) {
            result.addReason("描述关键词重合度较高（" + (int) Math.round(textScore) + "%）");
        }
        if (!hasText && !hasTags) {
            result.addReason("描述与标签信息不足，该维度得分较低");
        } else if (!hasTags) {
            result.addReason("未填写标签，匹配主要依赖文字描述");
        }
        return new double[]{round(textScore), round(tagScore), round(clamp(combined))};
    }

    // ------------------------------------------------------------------
    // A：辅助特征匹配（颜色 / 品牌 / 型号）
    // ------------------------------------------------------------------
    private double attrScore(MatchItem a, MatchItem b, MatchScore result) {
        boolean colorConflict = isConflict(a.getColor(), b.getColor());
        boolean brandConflict = isConflict(a.getBrand(), b.getBrand());
        boolean modelConflict = isConflict(a.getModelNo(), b.getModelNo());

        if (colorConflict) {
            result.addReason("颜色不一致（" + a.getColor() + " / " + b.getColor() + "）");
        }
        if (brandConflict) {
            result.addReason("品牌不一致（" + a.getBrand() + " / " + b.getBrand() + "）");
        }
        if (modelConflict) {
            result.addReason("型号不一致");
        }
        result.setConflict(colorConflict || brandConflict);

        if (!colorConflict && isSameValue(a.getColor(), b.getColor())) {
            result.addReason("颜色一致（" + a.getColor() + "）");
        }
        if (!brandConflict && isSameValue(a.getBrand(), b.getBrand())) {
            result.addReason("品牌一致（" + a.getBrand() + "）");
        }
        if (!modelConflict && isSameValue(a.getModelNo(), b.getModelNo())) {
            result.addReason("型号一致（" + a.getModelNo() + "）");
        }

        double color = fieldScore(a.getColor(), b.getColor());
        double brand = fieldScore(a.getBrand(), b.getBrand());
        double model = fieldScore(a.getModelNo(), b.getModelNo());
        boolean anyConflict = colorConflict || brandConflict || modelConflict;
        if (!anyConflict && color == MISSING_FIELD_SCORE && brand == MISSING_FIELD_SCORE && model == MISSING_FIELD_SCORE) {
            result.addReason("颜色、品牌、型号均未填写，辅助特征无法比较，已降权处理");
        }
        return round(clamp(0.45D * color + 0.45D * brand + 0.10D * model));
    }

    /** 单个辅助字段的得分：缺失按降权处理，冲突为 0，一致为 100 */
    private double fieldScore(String x, String y) {
        if (isBlank(x) || isBlank(y)) {
            return MISSING_FIELD_SCORE;
        }
        return isSameValue(x, y) ? 100D : 0D;
    }

    // ------------------------------------------------------------------
    // 工具方法
    // ------------------------------------------------------------------

    /** 是否构成明确冲突：双方都填写了且不相等（包含关系不算冲突） */
    private boolean isConflict(String x, String y) {
        if (isBlank(x) || isBlank(y)) {
            return false;
        }
        return !isSameValue(x, y);
    }

    /** 简化比较：忽略大小写与空白，允许包含关系（如“小米”与“小米科技”） */
    private boolean isSameValue(String x, String y) {
        if (isBlank(x) || isBlank(y)) {
            return false;
        }
        String a = simplifyPlace(x);
        String b = simplifyPlace(y);
        return a.equals(b) || a.contains(b) || b.contains(a);
    }

    private boolean isBlank(String value) {
        return value == null || value.isBlank();
    }

    private String safe(String value) {
        return value == null ? "" : value.trim();
    }

    /** 地点规范化：去空白、全角转半角、统一小写 */
    private String simplifyPlace(String place) {
        if (place == null) {
            return "";
        }
        StringBuilder sb = new StringBuilder(place.length());
        for (char c : place.toCharArray()) {
            if (Character.isWhitespace(c) || c == '\u3000') {
                continue;
            }
            if (c >= '\uFF01' && c <= '\uFF5E') {
                c = (char) (c - 0xFEE0);
            }
            if (Character.isLetterOrDigit(c) || c >= '\u4e00' && c <= '\u9fa5') {
                sb.append(Character.toLowerCase(c));
            }
        }
        return sb.toString();
    }

    private int commonPrefixLength(String a, String b) {
        int max = Math.min(a.length(), b.length());
        int i = 0;
        while (i < max && a.charAt(i) == b.charAt(i)) {
            i++;
        }
        return i;
    }

    private String pairKey(String a, String b) {
        return a.compareTo(b) <= 0 ? a + "|" + b : b + "|" + a;
    }

    private double clamp(double value) {
        return Math.max(0D, Math.min(100D, value));
    }

    private double round(double value) {
        return Math.round(value * 100D) / 100D;
    }
}
