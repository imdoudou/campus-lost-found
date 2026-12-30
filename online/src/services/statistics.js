'use strict';

/**
 * 数据统计模块：根据有效记录生成基础统计数据
 * 对应 Java 版 StatisticsService。
 */

const POST_APPROVED = 'APPROVED';
const POST_PENDING = 'PENDING';
const CLAIM_FINISHED = 'FINISHED';
const APPLY_PENDING = 'PENDING';

module.exports = function createStatisticsService(deps) {
  const { store, base, user } = deps;

  /** 概览数字卡片 */
  function overview() {
    const posts = store.all('item_post');
    const claims = store.all('claim_application');

    return {
      totalPosts: posts.length,
      lostCount: posts.filter((p) => p.post_type === 'LOST').length,
      foundCount: posts.filter((p) => p.post_type === 'FOUND').length,
      approvedCount: posts.filter((p) => p.status === POST_APPROVED).length,
      pendingCount: posts.filter((p) => p.status === POST_PENDING).length,
      finishedCount: posts.filter((p) => p.claim_status === CLAIM_FINISHED).length,
      userCount: user.countAll(),
      claimTotal: claims.length,
      claimPending: claims.filter((c) => c.status === APPLY_PENDING).length,
      tagCount: base.tagCount(),
      // 匹配记录数：体现核心匹配算法在平台上实际产出的候选推荐规模
      matchCount: store.count('match_record'),
      announcementCount: base.announcementPublishedCount()
    };
  }

  /** 后台待办数量：侧边栏红点提醒用（待审信息 / 待处理认领），只计数不返回明细 */
  function todoCount() {
    const pendingPosts = store.count('item_post', (p) => p.status === POST_PENDING);
    const pendingClaims = store.count('claim_application', (c) => c.status === APPLY_PENDING);
    return {
      pendingPosts,
      pendingClaims,
      total: pendingPosts + pendingClaims
    };
  }

  /** 各分类的有效记录数量 */
  function countByCategory() {
    const approved = store.all('item_post').filter((p) => p.status === POST_APPROVED);
    const counter = new Map();
    for (const p of approved) {
      const c = store.findById('item_category', p.category_id);
      if (!c) continue;
      counter.set(c.name, (counter.get(c.name) || 0) + 1);
    }
    return [...counter.entries()]
      .map(([name, value]) => ({ name, value }))
      .sort((a, b) => b.value - a.value);
  }

  /** 各分类分别统计失物与招领数量 */
  function countByCategoryAndType() {
    const approved = store.all('item_post').filter((p) => p.status === POST_APPROVED);
    const counter = new Map();
    for (const p of approved) {
      const c = store.findById('item_category', p.category_id);
      if (!c) continue;
      const key = c.name + '\u0000' + p.post_type;
      counter.set(key, (counter.get(key) || 0) + 1);
    }
    return [...counter.entries()]
      .map(([key, value]) => {
        const [name, type] = key.split('\u0000');
        const cat = store.findOne('item_category', (c) => c.name === name);
        return { name, type, value, _sort: cat ? Number(cat.sort) || 0 : 0 };
      })
      .sort((a, b) => a._sort - b._sort)
      .map(({ _sort, ...rest }) => rest);
  }

  /** 地点分布（前 10） */
  function countByPlace() {
    const approved = store.all('item_post').filter((p) =>
      p.status === POST_APPROVED && p.place !== null && p.place !== undefined && String(p.place) !== '');
    const counter = new Map();
    for (const p of approved) counter.set(p.place, (counter.get(p.place) || 0) + 1);
    return [...counter.entries()]
      .map(([name, value]) => ({ name, value }))
      .sort((a, b) => b.value - a.value)
      .slice(0, 10);
  }

  /** 最常被使用的标签（Top 10），体现标签在平台中的使用情况 */
  function countByTag() {
    const approvedIds = new Set(
      store.all('item_post').filter((p) => p.status === POST_APPROVED).map((p) => Number(p.id))
    );
    const counter = new Map();
    for (const rel of store.all('item_tag_rel')) {
      if (!approvedIds.has(Number(rel.post_id))) continue;
      const t = store.findById('item_tag', rel.tag_id);
      if (!t) continue;
      counter.set(t.name, (counter.get(t.name) || 0) + 1);
    }
    return [...counter.entries()]
      .map(([name, value]) => ({ name, value }))
      .sort((a, b) => b.value - a.value)
      .slice(0, 10);
  }

  /** 按类型与状态统计记录数量 */
  function countByTypeAndStatus() {
    const counter = new Map();
    for (const p of store.all('item_post')) {
      const key = p.post_type + '\u0000' + p.status;
      counter.set(key, (counter.get(key) || 0) + 1);
    }
    return [...counter.entries()].map(([key, value]) => {
      const [type, status] = key.split('\u0000');
      return { type, status, value };
    });
  }

  /** 认领状态分布 */
  function countClaimStatus() {
    const counter = new Map();
    for (const c of store.all('claim_application')) {
      counter.set(c.status, (counter.get(c.status) || 0) + 1);
    }
    return [...counter.entries()].map(([name, value]) => ({ name, value }));
  }

  /** 近 30 天发布趋势（按天、按类型） */
  function countTrend() {
    const start = new Date();
    start.setHours(0, 0, 0, 0);
    start.setDate(start.getDate() - 29);
    const startText = fmtDate(start);

    const counter = new Map();
    for (const p of store.all('item_post')) {
      const day = String(p.create_time || '').substring(0, 10);
      if (day === '' || day < startText) continue;
      const key = day + '\u0000' + p.post_type;
      counter.set(key, (counter.get(key) || 0) + 1);
    }
    return [...counter.entries()]
      .map(([key, value]) => {
        const [name, type] = key.split('\u0000');
        return { name, type, value };
      })
      .sort((a, b) => a.name.localeCompare(b.name));
  }

  function fmtDate(d) {
    const p = (n) => String(n).padStart(2, '0');
    return `${d.getFullYear()}-${p(d.getMonth() + 1)}-${p(d.getDate())}`;
  }

  /** 图表数据 */
  function charts() {
    return {
      byCategory: countByCategory(),
      byCategoryAndType: countByCategoryAndType(),
      byPlace: countByPlace(),
      byTag: countByTag(),
      byTypeAndStatus: countByTypeAndStatus(),
      claimStatus: countClaimStatus(),
      trend: countTrend()
    };
  }

  return { overview, todoCount, charts };
};
