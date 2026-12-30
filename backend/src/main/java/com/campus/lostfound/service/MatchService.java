package com.campus.lostfound.service;

import com.baomidou.mybatisplus.core.conditions.query.LambdaQueryWrapper;
import com.campus.lostfound.algorithm.MatchEngine;
import com.campus.lostfound.algorithm.MatchItem;
import com.campus.lostfound.algorithm.MatchScore;
import com.campus.lostfound.auth.UserContext;
import com.campus.lostfound.common.BusinessException;
import com.campus.lostfound.common.Constants;
import com.campus.lostfound.config.CampusProperties;
import com.campus.lostfound.dto.*;
import com.campus.lostfound.entity.ItemPost;
import com.campus.lostfound.entity.MatchGroundTruth;
import com.campus.lostfound.entity.MatchRecord;
import com.campus.lostfound.mapper.ItemPostMapper;
import com.campus.lostfound.mapper.ItemTagRelMapper;
import com.campus.lostfound.mapper.MatchGroundTruthMapper;
import com.campus.lostfound.mapper.MatchRecordMapper;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.math.BigDecimal;
import java.util.*;
import java.util.stream.Collectors;

/**
 * 物品特征匹配模块（项目核心功能）
 * <p>
 * 约束：候选匹配只发生在“类型不同”且“已通过审核、仍处于有效状态”的记录之间，
 * 即失物记录只与招领记录比较；已完成归还、已撤回、已下架或未审核的记录不参与匹配。
 */
@Slf4j
@Service
@RequiredArgsConstructor
public class MatchService {

    private final ItemPostMapper postMapper;
    private final ItemTagRelMapper tagRelMapper;
    private final MatchRecordMapper matchRecordMapper;
    private final MatchGroundTruthMapper groundTruthMapper;
    private final MatchEngine matchEngine;
    private final CampusProperties properties;
    private final NotificationService notificationService;

    /**
     * 查询某条记录的候选匹配结果（按综合得分降序）
     */
    public List<MatchResultVO> candidates(Long postId) {
        ItemPost post = postMapper.selectById(postId);
        if (post == null) {
            throw BusinessException.notFound("物品信息不存在或已被删除");
        }
        Long currentUserId = UserContext.get() == null ? null : UserContext.get().getUserId();
        boolean owner = currentUserId != null && currentUserId.equals(post.getUserId());
        boolean admin = UserContext.isAdmin();

        if (Constants.POST_WITHDRAWN.equals(post.getStatus()) || Constants.POST_REJECTED.equals(post.getStatus())) {
            throw new BusinessException("该信息已撤回或未通过审核，不参与候选匹配");
        }
        if (!Constants.POST_APPROVED.equals(post.getStatus()) && !owner && !admin) {
            throw BusinessException.forbidden("该信息尚未通过审核，无法查看候选匹配结果");
        }

        PostVO sourceVo = postMapper.selectPostDetail(postId);
        sourceVo.setTags(toTagVoList(postId));
        MatchItem source = toMatchItem(sourceVo);

        String oppositeType = Constants.TYPE_LOST.equals(post.getPostType())
                ? Constants.TYPE_FOUND : Constants.TYPE_LOST;
        List<PostVO> candidateVos = postMapper.selectMatchCandidates(oppositeType, postId);

        return scoreAndRank(source, candidateVos, true);
    }

    /**
     * 审核通过后刷新候选匹配记录，并在存在高相似候选时通知发布者
     */
    @Transactional(rollbackFor = Exception.class)
    public void refreshMatches(Long postId) {
        ItemPost post = postMapper.selectById(postId);
        if (post == null || !Constants.POST_APPROVED.equals(post.getStatus())) {
            return;
        }
        try {
            PostVO sourceVo = postMapper.selectPostDetail(postId);
            sourceVo.setTags(toTagVoList(postId));
            MatchItem source = toMatchItem(sourceVo);

            String oppositeType = Constants.TYPE_LOST.equals(post.getPostType())
                    ? Constants.TYPE_FOUND : Constants.TYPE_LOST;
            List<PostVO> candidateVos = postMapper.selectMatchCandidates(oppositeType, postId);
            List<MatchResultVO> matches = scoreAndRank(source, candidateVos, false);

            for (MatchResultVO match : matches) {
                MatchRecord record = new MatchRecord();
                if (Constants.TYPE_LOST.equals(post.getPostType())) {
                    record.setLostPostId(postId);
                    record.setFoundPostId(match.getCandidate().getId());
                } else {
                    record.setLostPostId(match.getCandidate().getId());
                    record.setFoundPostId(postId);
                }
                record.setScore(BigDecimal.valueOf(match.getScore()));
                record.setDetail(buildDetail(match));
                matchRecordMapper.upsert(record);
            }

            if (!matches.isEmpty()) {
                MatchResultVO best = matches.get(0);
                notificationService.send(post.getUserId(), Constants.NOTIFY_MATCH,
                        "发现 " + matches.size() + " 条相似候选记录",
                        "系统为「" + post.getTitle() + "」推荐了匹配度最高的记录「" + best.getCandidate().getTitle()
                                + "」（匹配度 " + Math.round(best.getScore()) + " 分），点击查看详情。",
                        best.getCandidate().getId());
            }
        } catch (Exception e) {
            log.warn("生成候选匹配记录失败：postId={}, {}", postId, e.getMessage());
        }
    }

    /**
     * 查询已持久化的候选匹配记录
     */
    public List<MatchRecord> history(Long postId) {
        return matchRecordMapper.selectList(new LambdaQueryWrapper<MatchRecord>()
                .and(w -> w.eq(MatchRecord::getLostPostId, postId).or().eq(MatchRecord::getFoundPostId, postId))
                .orderByDesc(MatchRecord::getScore));
    }

    // ------------------------------------------------------------------
    // 匹配效果评估
    // ------------------------------------------------------------------

    /**
     * 基于人工标注数据评估匹配效果：
     * 计算准确率、精确率、召回率、F1 值以及 Top-3 命中率。
     */
    public EvaluationVO evaluate() {
        int threshold = properties.getMatch().getThreshold();
        EvaluationVO result = new EvaluationVO();
        result.setThreshold(threshold);

        List<MatchGroundTruth> truths = groundTruthMapper.selectList(null);
        result.setTotalPairs(truths.size());

        Map<Long, MatchItem> itemCache = new HashMap<>();
        int tp = 0, fp = 0, fn = 0, tn = 0, positive = 0;

        for (MatchGroundTruth truth : truths) {
            MatchItem lost = itemCache.computeIfAbsent(truth.getLostPostId(), this::loadMatchItem);
            MatchItem found = itemCache.computeIfAbsent(truth.getFoundPostId(), this::loadMatchItem);
            double score = (lost == null || found == null) ? 0D : matchEngine.score(lost, found).getTotal();
            boolean predicted = score >= threshold;
            boolean actual = truth.getLabel() != null && truth.getLabel() == 1;
            if (actual) {
                positive++;
            }
            if (predicted && actual) {
                tp++;
            } else if (predicted) {
                fp++;
            } else if (actual) {
                fn++;
            } else {
                tn++;
            }

            EvaluationVO.EvalRow row = new EvaluationVO.EvalRow();
            row.setLostPostId(truth.getLostPostId());
            row.setFoundPostId(truth.getFoundPostId());
            row.setLabel(truth.getLabel());
            row.setScore(score);
            row.setPredictedPositive(predicted);
            row.setCorrect(predicted == actual);
            row.setRemark(truth.getRemark());
            result.getRows().add(row);
        }

        result.setPositivePairs(positive);
        result.setTruePositive(tp);
        result.setFalsePositive(fp);
        result.setFalseNegative(fn);
        result.setTrueNegative(tn);
        int total = truths.size();
        result.setAccuracy(total == 0 ? 0 : round((tp + tn) * 100D / total));
        result.setPrecision(safeDiv(tp, tp + fp));
        result.setRecall(safeDiv(tp, tp + fn));
        double p = result.getPrecision() / 100D;
        double r = result.getRecall() / 100D;
        result.setF1(p + r == 0 ? 0 : round(2 * p * r / (p + r) * 100D));

        // Top-3 命中率：每条标注为相关的失物记录，其候选结果前 3 名是否包含标注的招领记录
        int top3Hit = 0;
        int positiveLostCount = 0;
        Set<Long> handled = new HashSet<>();
        for (MatchGroundTruth truth : truths) {
            if (truth.getLabel() == null || truth.getLabel() != 1 || !handled.add(truth.getLostPostId())) {
                continue;
            }
            positiveLostCount++;
            MatchItem source = itemCache.computeIfAbsent(truth.getLostPostId(), this::loadMatchItem);
            if (source == null) {
                continue;
            }
            List<PostVO> pool = postMapper.selectMatchCandidates(Constants.TYPE_FOUND, source.getPostId());
            List<MatchResultVO> ranked = scoreAndRank(source, pool, false).stream()
                    .limit(3).collect(Collectors.toList());
            boolean hit = ranked.stream().anyMatch(m -> m.getCandidate().getId().equals(truth.getFoundPostId()));
            if (hit) {
                top3Hit++;
            }
        }
        result.setTop3Hit(top3Hit);
        result.setTop3HitRate(safeDiv(top3Hit, positiveLostCount));
        return result;
    }

    // ------------------------------------------------------------------
    // 内部方法
    // ------------------------------------------------------------------

    /** 对候选集合打分、按阈值过滤并按得分排序，最多返回 topN 条 */
    private List<MatchResultVO> scoreAndRank(MatchItem source, List<PostVO> candidates, boolean maskContact) {
        List<MatchResultVO> results = new ArrayList<>();
        if (candidates == null || candidates.isEmpty()) {
            return results;
        }

        // 批量加载候选记录的标签，避免逐条查询
        List<Long> ids = candidates.stream().map(PostVO::getId).collect(Collectors.toList());
        Map<Long, List<PostTagVO>> tagMap = tagRelMapper.selectTagsByPostIds(ids).stream()
                .collect(Collectors.groupingBy(PostTagVO::getPostId));

        int threshold = properties.getMatch().getThreshold();
        int topN = properties.getMatch().getTopN();

        for (PostVO candidate : candidates) {
            List<PostTagVO> tagRows = tagMap.getOrDefault(candidate.getId(), List.of());
            List<TagVO> tags = tagRows.stream()
                    .map(r -> new TagVO(r.getTagId(), r.getTagName(), r.getTagGroup()))
                    .collect(Collectors.toList());
            candidate.setTags(tags);

            MatchItem target = MatchItem.of(candidate,
                    tags.stream().map(TagVO::getName).collect(Collectors.toList()));
            MatchScore score = matchEngine.score(source, target);
            if (score.getTotal() < threshold) {
                continue;
            }

            MatchResultVO vo = new MatchResultVO();
            vo.setSourcePostId(source.getPostId());
            if (maskContact) {
                // 候选记录属于其他用户，联系方式与核验特征不对外展示
                candidate.setContact(null);
            }
            candidate.setSecretFeature(null);
            candidate.setOwnerView(false);
            vo.setCandidate(candidate);
            vo.setScore(score.getTotal());
            vo.setCategoryScore(score.getCategoryScore());
            vo.setPlaceScore(score.getPlaceScore());
            vo.setTimeScore(score.getTimeScore());
            vo.setDescScore(score.getDescScore());
            vo.setAttrScore(score.getAttrScore());
            vo.setTextScore(score.getTextScore());
            vo.setTagScore(score.getTagScore());
            vo.setCommonTags(score.getCommonTags());
            vo.setReasons(score.getReasons());
            vo.setConflict(score.isConflict());
            results.add(vo);
        }

        results.sort(Comparator.comparingDouble(MatchResultVO::getScore).reversed());
        return results.size() > topN ? new ArrayList<>(results.subList(0, topN)) : results;
    }

    private MatchItem loadMatchItem(Long postId) {
        PostVO vo = postMapper.selectPostDetail(postId);
        if (vo == null) {
            return null;
        }
        vo.setTags(toTagVoList(postId));
        return toMatchItem(vo);
    }

    private MatchItem toMatchItem(PostVO vo) {
        List<String> tags = vo.getTags() == null ? List.of()
                : vo.getTags().stream().map(TagVO::getName).collect(Collectors.toList());
        return MatchItem.of(vo, tags);
    }

    private List<TagVO> toTagVoList(Long postId) {
        return tagRelMapper.selectTagsByPostId(postId).stream()
                .map(r -> new TagVO(r.getTagId(), r.getTagName(), r.getTagGroup()))
                .collect(Collectors.toList());
    }

    private String buildDetail(MatchResultVO match) {
        String detail = String.format(
                "总分%.2f（类别%.1f/地点%.1f/时间%.1f/描述%.1f/属性%.1f；文字%.1f/标签%.1f）%s%s",
                match.getScore(), match.getCategoryScore(), match.getPlaceScore(), match.getTimeScore(),
                match.getDescScore(), match.getAttrScore(), match.getTextScore(), match.getTagScore(),
                match.getConflict() ? "；存在关键属性冲突" : "",
                match.getCommonTags().isEmpty() ? "" : "；共同标签：" + String.join("、", match.getCommonTags()));
        return detail.length() > 1000 ? detail.substring(0, 1000) : detail;
    }

    private double safeDiv(int numerator, int denominator) {
        return denominator == 0 ? 0D : round(numerator * 100D / denominator);
    }

    private double round(double value) {
        return Math.round(value * 100D) / 100D;
    }
}
