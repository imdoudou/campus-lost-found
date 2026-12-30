'use strict';

/**
 * 物品特征匹配模块（项目核心功能）
 * 对应 Java 版 MatchService。
 *
 * 约束：候选匹配只发生在「类型不同」且「已通过审核、仍处于有效状态」的记录之间，
 * 即失物记录只与招领记录比较；已完成归还、已撤回、已下架或未审核的记录不参与匹配。
 */

const { BizError } = require('../util');
const algo = require('../algorithm');

const TYPE_LOST = 'LOST';
const TYPE_FOUND = 'FOUND';
const POST_APPROVED = 'APPROVED';
const POST_WITHDRAWN = 'WITHDRAWN';
const POST_REJECTED = 'REJECTED';
const CLAIM_FINISHED = 'FINISHED';
const NOTIFY_MATCH = 'MATCH';

module.exports = function createMatchService(deps) {
  const { store, config, notification, post, user } = deps;

  // ------------------------------------------------------------------
  // 输入构造
  // ------------------------------------------------------------------

  function toMatchItemFromRow(row) {
    const vo = post.toVo(row);
    const tags = post.tagsOf(row.id).map((t) => t.name);
    return algo.toMatchItem(vo, tags);
  }

  function loadMatchItem(postId) {
    const row = store.findById('item_post', postId);
    if (!row) return null;
    return toMatchItemFromRow(row);
  }

  // ------------------------------------------------------------------
  // 候选匹配
  // ------------------------------------------------------------------

  /** 参与匹配的候选记录：指定类型、已审核通过且处于有效状态 */
  function matchCandidateRows(oppositeType, excludeId) {
    return store.find('item_post', (r) =>
      r.post_type === oppositeType
      && r.status === POST_APPROVED
      && r.claim_status !== CLAIM_FINISHED
      && (excludeId === null || excludeId === undefined || Number(r.id) !== Number(excludeId)));
  }

  /**
   * 对候选集合打分、按阈值过滤并按得分排序，最多返回 topN 条
   * @param {object} source 源记录（MatchItem）
   * @param {Array} candidateRows 候选行记录
   * @param {boolean} maskContact 是否隐藏候选记录的联系方式
   */
  function scoreAndRank(source, candidateRows, maskContact) {
    const results = [];
    if (!candidateRows || candidateRows.length === 0) return results;

    const threshold = config.match.threshold;
    const topN = config.match.topN;

    for (const row of candidateRows) {
      const vo = post.toVo(row);
      vo.tags = post.tagsOf(row.id);
      vo.images = post.imagesOf(row.id);

      const tags = vo.tags.map((t) => t.name);
      const target = algo.toMatchItem(vo, tags);
      const sc = algo.score(source, target, config.match.weights);
      if (sc.total < threshold) continue;

      if (maskContact) {
        // 候选记录属于其他用户，联系方式与核验特征不对外展示
        vo.contact = null;
      }
      vo.secretFeature = null;
      vo.ownerView = false;

      results.push({
        sourcePostId: source.postId,
        candidate: vo,
        score: sc.total,
        categoryScore: sc.categoryScore,
        placeScore: sc.placeScore,
        timeScore: sc.timeScore,
        descScore: sc.descScore,
        attrScore: sc.attrScore,
        textScore: sc.textScore,
        tagScore: sc.tagScore,
        commonTags: sc.commonTags,
        reasons: sc.reasons,
        conflict: sc.conflict
      });
    }

    results.sort((a, b) => b.score - a.score);
    return results.length > topN ? results.slice(0, topN) : results;
  }

  /** 查询某条记录的候选匹配结果（按综合得分降序） */
  function candidates(postId, currentUser) {
    const row = store.findById('item_post', postId);
    if (!row) throw BizError.notFound('物品信息不存在或已被删除');

    const owner = !!(currentUser && Number(currentUser.userId) === Number(row.user_id));
    const admin = !!(currentUser && currentUser.isAdmin);

    if (row.status === POST_WITHDRAWN || row.status === POST_REJECTED) {
      throw new BizError('该信息已撤回或未通过审核，不参与候选匹配', 400);
    }
    if (row.status !== POST_APPROVED && !owner && !admin) {
      throw BizError.forbidden('该信息尚未通过审核，无法查看候选匹配结果');
    }

    const source = toMatchItemFromRow(row);
    const oppositeType = row.post_type === TYPE_LOST ? TYPE_FOUND : TYPE_LOST;
    const pool = matchCandidateRows(oppositeType, postId);
    return scoreAndRank(source, pool, true);
  }

  /** 匹配详情文字（写入 match_record.detail） */
  function buildDetail(m) {
    const f = (v, n) => Number(v).toFixed(n);
    let detail = '总分' + f(m.score, 2)
      + '（类别' + f(m.categoryScore, 1)
      + '/地点' + f(m.placeScore, 1)
      + '/时间' + f(m.timeScore, 1)
      + '/描述' + f(m.descScore, 1)
      + '/属性' + f(m.attrScore, 1)
      + '；文字' + f(m.textScore, 1)
      + '/标签' + f(m.tagScore, 1) + '）'
      + (m.conflict ? '；存在关键属性冲突' : '')
      + (m.commonTags.length === 0 ? '' : '；共同标签：' + m.commonTags.join('、'));
    return detail.length > 1000 ? detail.substring(0, 1000) : detail;
  }

  /** 写入或更新匹配记录（等价于 MySQL 的 ON DUPLICATE KEY UPDATE） */
  function upsertMatchRecord(lostPostId, foundPostId, score, detail) {
    const exist = store.findOne('match_record', (r) =>
      Number(r.lost_post_id) === Number(lostPostId)
      && Number(r.found_post_id) === Number(foundPostId));
    if (exist) {
      store.update('match_record', exist.id, { score, detail });
    } else {
      store.insert('match_record', {
        lost_post_id: Number(lostPostId),
        found_post_id: Number(foundPostId),
        score,
        detail
      });
    }
  }

  /** 审核通过后刷新候选匹配记录，并在存在高相似候选时通知发布者 */
  function refreshMatches(postId) {
    const row = store.findById('item_post', postId);
    if (!row || row.status !== POST_APPROVED) return;

    try {
      const source = toMatchItemFromRow(row);
      const oppositeType = row.post_type === TYPE_LOST ? TYPE_FOUND : TYPE_LOST;
      const pool = matchCandidateRows(oppositeType, postId);
      const matches = scoreAndRank(source, pool, false);

      for (const m of matches) {
        const candId = m.candidate.id;
        if (row.post_type === TYPE_LOST) {
          upsertMatchRecord(postId, candId, m.score, buildDetail(m));
        } else {
          upsertMatchRecord(candId, postId, m.score, buildDetail(m));
        }
      }

      if (matches.length > 0) {
        const best = matches[0];
        notification.send(row.user_id, NOTIFY_MATCH,
          '发现 ' + matches.length + ' 条相似候选记录',
          '系统为「' + row.title + '」推荐了匹配度最高的记录「' + best.candidate.title
            + '」（匹配度 ' + Math.round(best.score) + ' 分），点击查看详情。',
          best.candidate.id);
      }
    } catch (e) {
      // 幂等：生成候选匹配失败不应影响审核主流程
      console.warn('[match] 生成候选匹配记录失败：postId=' + postId + ' ' + e.message);
    }
  }

  /** 查询已持久化的候选匹配记录 */
  function history(postId) {
    return store.find('match_record', (r) =>
      Number(r.lost_post_id) === Number(postId) || Number(r.found_post_id) === Number(postId))
      .sort((a, b) => Number(b.score) - Number(a.score))
      .map((r) => ({
        id: r.id,
        lostPostId: r.lost_post_id,
        foundPostId: r.found_post_id,
        score: r.score,
        detail: r.detail,
        createTime: r.create_time
      }));
  }

  // ------------------------------------------------------------------
  // 匹配效果评估
  // ------------------------------------------------------------------

  function round2(v) {
    return Math.round(v * 100) / 100;
  }

  function safeDiv(numerator, denominator) {
    return denominator === 0 ? 0 : round2((numerator * 100) / denominator);
  }

  /**
   * 基于人工标注数据评估匹配效果：
   * 计算准确率、精确率、召回率、F1 值以及 Top-3 命中率。
   */
  function evaluate() {
    const threshold = config.match.threshold;
    const truths = store.all('match_ground_truth').slice();
    const cache = new Map();
    const load = (id) => {
      const key = Number(id);
      if (!cache.has(key)) cache.set(key, loadMatchItem(key));
      return cache.get(key);
    };

    let tp = 0, fp = 0, fn = 0, tn = 0, positive = 0;
    const rows = [];

    for (const t of truths) {
      const lost = load(t.lost_post_id);
      const found = load(t.found_post_id);
      const score = (!lost || !found) ? 0 : algo.score(lost, found, config.match.weights).total;
      const predicted = score >= threshold;
      const actual = t.label !== null && t.label !== undefined && Number(t.label) === 1;
      if (actual) positive++;
      if (predicted && actual) tp++;
      else if (predicted) fp++;
      else if (actual) fn++;
      else tn++;

      rows.push({
        lostPostId: t.lost_post_id,
        foundPostId: t.found_post_id,
        label: t.label,
        score,
        predictedPositive: predicted,
        correct: predicted === actual,
        remark: t.remark
      });
    }

    const total = truths.length;
    const accuracy = total === 0 ? 0 : round2(((tp + tn) * 100) / total);
    const precision = safeDiv(tp, tp + fp);
    const recall = safeDiv(tp, tp + fn);
    const p = precision / 100;
    const r = recall / 100;
    const f1 = p + r === 0 ? 0 : round2(((2 * p * r) / (p + r)) * 100);

    // Top-3 命中率：每条标注为相关的失物记录，其候选结果前 3 名是否包含标注的招领记录
    let top3Hit = 0;
    let positiveLostCount = 0;
    const handled = new Set();
    for (const t of truths) {
      const label = Number(t.label);
      const key = Number(t.lost_post_id);
      if (label !== 1 || handled.has(key)) continue;
      handled.add(key);
      positiveLostCount++;

      const source = load(t.lost_post_id);
      if (!source) continue;
      const pool = matchCandidateRows(TYPE_FOUND, source.postId);
      const ranked = scoreAndRank(source, pool, false).slice(0, 3);
      if (ranked.some((m) => Number(m.candidate.id) === Number(t.found_post_id))) {
        top3Hit++;
      }
    }

    return {
      threshold,
      totalPairs: total,
      positivePairs: positive,
      truePositive: tp,
      falsePositive: fp,
      falseNegative: fn,
      trueNegative: tn,
      accuracy,
      precision,
      recall,
      f1,
      top3Hit,
      top3HitRate: safeDiv(top3Hit, positiveLostCount),
      rows
    };
  }

  return {
    candidates,
    refreshMatches,
    history,
    evaluate,
    buildDetail,
    loadMatchItem
  };
};
