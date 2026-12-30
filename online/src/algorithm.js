'use strict';

/**
 * 物品特征匹配算法（本项目核心）——与 Java 版 MatchEngine / KeywordExtractor 逐条对齐
 * =============================================================================
 *
 * 综合匹配得分：
 *
 *     S(L, F) = 0.25C + 0.20P + 0.20T + 0.20D + 0.15A
 *
 * 其中各维度分值均归一化到 0-100：
 *   C 物品类别匹配度；P 地点相似度；T 时间接近程度；
 *   D 描述相似度 = 0.6 × 文字关键词相似度 + 0.4 × 标签相似度（标签为本项目创新点）；
 *   A 颜色、品牌、型号等辅助特征匹配度。
 *
 * 三条关键设计（与 Java 版一致）：
 *   1. 字段缺失按「降权」处理（记 50 分），字段冲突按「否定」处理（记 0 分并对总分乘惩罚系数）；
 *   2. 关键词集合为空时不返回虚高分数，避免除零与无意义的高相似度；
 *   3. 每个维度记录可读的匹配原因，便于用户理解推荐依据。
 */

// ---------------------------------------------------------------------------
// 常量
// ---------------------------------------------------------------------------

/** 辅助属性字段缺失时的得分：既不给满分（未知不等于一致），也不给零分（未知不等于冲突） */
const MISSING_FIELD_SCORE = 50;

/** 关键属性冲突时对综合得分的惩罚系数 */
const CONFLICT_PENALTY = 0.75;

/** 描述维度中标签相似度所占的比重，其余为文字关键词相似度 */
const TAG_WEIGHT_IN_DESC = 0.40;

/** 事先定义的兼容类别（分类名组合，顺序无关） */
const COMPATIBLE_CATEGORIES = new Set([
  '电子产品|其他',
  '证件卡类|其他',
  '书籍教材|其他',
  '钥匙挂件|其他',
  '水杯餐具|其他',
  '雨伞|其他',
  '衣物鞋帽|体育用品'
]);

/** 地点被视为「同一区域」的最小公共前缀长度，例如「图书馆一楼」与「图书馆三楼」 */
const SAME_AREA_PREFIX = 3;

// ---------------------------------------------------------------------------
// 关键词提取
// ---------------------------------------------------------------------------

/**
 * 停用词：去掉描述中普遍出现、对区分物品没有帮助的词与二字组合。
 * 基础版本采用「文本规范化 + 二元组切分 + 停用词过滤」的简化方案，
 * 不引入额外的中文分词工具，符合课程设计中「关键词规范化及简单词库」的实现要求。
 */
const STOP_WORDS = new Set([
  '的', '了', '在', '是', '和', '与', '及', '或', '有', '我', '他', '她', '它',
  '一个', '一张', '一副', '一把', '一串', '一本', '一支', '一件', '一只', '一条',
  '这个', '那个', '我们', '他们', '自己', '什么', '如果', '因为', '所以', '但是',
  '并且', '以及', '还有', '可以', '已经', '大约', '左右', '大概', '里面', '上面',
  '下面', '旁边', '时候', '地方', '东西', '物品', '相关', '进行', '使用', '非常',
  '丢失', '遗失', '丢失的', '捡到', '拾到', '捡拾', '发现', '看到', '遇见', '位于',
  '请', '谢谢', '麻烦', '联系', '希望', '可能', '应该', '记得', '原本', '当时'
]);

const ASCII_TOKEN = /[a-z0-9]+/g;
const CJK_SEGMENT = /[\u4e00-\u9fa5]+/g;

/** 是否空白字符（对齐 Java Character.isWhitespace + 全角空格） */
function isWhitespace(ch) {
  if (ch === '\u3000') return true;
  return /[\t\n\v\f\r \u001c-\u001f\u1680\u2000-\u200a\u2028\u2029\u205f]/.test(ch);
}

/** 是否字母或数字（对齐 Java Character.isLetterOrDigit，含中日韩汉字） */
function isLetterOrDigit(ch) {
  return /[\p{L}\p{N}]/u.test(ch);
}

/**
 * 文本规范化：去空白、统一全角字符、标点转空格作为分词边界、字母数字转小写。
 * 注意：与原实现一致，空白字符被「删除」而非替换为空格。
 */
function normalize(text) {
  if (text === null || text === undefined) return '';
  const src = String(text);
  let out = '';
  for (const ch of src) {
    if (isWhitespace(ch)) continue;
    const code = ch.codePointAt(0);
    if (code >= 0xff01 && code <= 0xff5e) {
      // 全角转半角
      const half = String.fromCharCode(code - 0xfee0);
      out += isLetterOrDigit(half) ? half.toLowerCase() : ' ';
      continue;
    }
    out += isLetterOrDigit(ch) ? ch.toLowerCase() : ' ';
  }
  return out;
}

/**
 * 从若干文本中提取关键词集合（中文使用二元组，英文数字使用整词）
 * @returns {Set<string>}
 */
function extract(...texts) {
  const parts = [];
  for (const t of texts) {
    if (t !== null && t !== undefined && String(t).trim() !== '') {
      parts.push(String(t));
    }
  }
  const normalized = normalize(parts.join(' '));
  const tokens = new Set();
  if (normalized.trim() === '') return tokens;

  // 先收集 ASCII 单词（长度 >= 2），再收集中文二元组，保持与原实现一致的插入顺序
  ASCII_TOKEN.lastIndex = 0;
  let m;
  while ((m = ASCII_TOKEN.exec(normalized)) !== null) {
    if (m[0].length >= 2) tokens.add(m[0]);
  }

  CJK_SEGMENT.lastIndex = 0;
  while ((m = CJK_SEGMENT.exec(normalized)) !== null) {
    const seg = m[0];
    if (seg.length === 1) {
      tokens.add(seg);
      continue;
    }
    for (let i = 0; i + 2 <= seg.length; i++) {
      tokens.add(seg.substring(i, i + 2));
    }
  }

  for (const w of STOP_WORDS) tokens.delete(w);
  return tokens;
}

/**
 * Jaccard 相似度 |A ∩ B| / |A ∪ B|，返回 0-100 的百分制分数。
 * 两个集合都为空时返回 0，避免除零与虚高分数。
 */
function jaccard(a, b) {
  if (!a || !b || a.size === 0 || b.size === 0) return 0;
  let inter = 0;
  for (const t of a) if (b.has(t)) inter++;
  const union = a.size + b.size - inter;
  if (union === 0) return 0;
  return (inter * 100) / union;
}

/** 求两个集合的交集，保持 a 的顺序 */
function intersect(a, b) {
  const result = [];
  if (!a || !b) return result;
  for (const t of a) if (b.has(t)) result.push(t);
  return result;
}

// ---------------------------------------------------------------------------
// 匹配引擎
// ---------------------------------------------------------------------------

function clamp(v) {
  return Math.max(0, Math.min(100, v));
}

function round(v) {
  return Math.round(v * 100) / 100;
}

function isBlank(v) {
  return v === null || v === undefined || String(v).trim() === '';
}

function safe(v) {
  return v === null || v === undefined ? '' : String(v).trim();
}

/** 地点规范化：去空白、全角转半角、统一小写、仅保留字母数字与汉字 */
function simplifyPlace(place) {
  if (place === null || place === undefined) return '';
  let out = '';
  for (const ch of String(place)) {
    if (isWhitespace(ch)) continue;
    let c = ch;
    const code = ch.codePointAt(0);
    if (code >= 0xff01 && code <= 0xff5e) {
      c = String.fromCharCode(code - 0xfee0);
    }
    if (/[\p{L}\p{N}]/u.test(c)) out += c.toLowerCase();
  }
  return out;
}

/** 简化比较：忽略大小写与空白，允许包含关系（如「小米」与「小米科技」） */
function isSameValue(x, y) {
  if (isBlank(x) || isBlank(y)) return false;
  const a = simplifyPlace(x);
  const b = simplifyPlace(y);
  if (a === '' || b === '') return false;
  return a === b || a.includes(b) || b.includes(a);
}

/** 是否构成明确冲突：双方都填写了且不相等（包含关系不算冲突） */
function isConflict(x, y) {
  if (isBlank(x) || isBlank(y)) return false;
  return !isSameValue(x, y);
}

/** 单个辅助字段的得分：缺失按降权处理，冲突为 0，一致为 100 */
function fieldScore(x, y) {
  if (isBlank(x) || isBlank(y)) return MISSING_FIELD_SCORE;
  return isSameValue(x, y) ? 100 : 0;
}

function commonPrefixLength(a, b) {
  const max = Math.min(a.length, b.length);
  let i = 0;
  while (i < max && a.charAt(i) === b.charAt(i)) i++;
  return i;
}

function pairKey(a, b) {
  return a <= b ? a + '|' + b : b + '|' + a;
}

/** 解析 "YYYY-MM-DD HH:mm:ss" / ISO 时间为本地 Date；无法解析返回 null */
function toDate(value) {
  if (!value) return null;
  if (value instanceof Date) return Number.isNaN(value.getTime()) ? null : value;
  const text = String(value).trim();
  const m = text.match(
    /^(\d{4})-(\d{2})-(\d{2})(?:[ T](\d{2}):(\d{2})(?::(\d{2}))?)?/
  );
  if (!m) {
    const d = new Date(text);
    return Number.isNaN(d.getTime()) ? null : d;
  }
  return new Date(
    Number(m[1]), Number(m[2]) - 1, Number(m[3]),
    Number(m[4] || 0), Number(m[5] || 0), Number(m[6] || 0)
  );
}

/** 空的评分累加器 */
function newScore() {
  return {
    total: 0,
    categoryScore: 0,
    placeScore: 0,
    timeScore: 0,
    descScore: 0,
    attrScore: 0,
    textScore: 0,
    tagScore: 0,
    conflict: false,
    commonTags: [],
    reasons: []
  };
}

// --- C：类别匹配 ----------------------------------------------------------

function categoryScore(a, b, result) {
  if (a.categoryId !== null && a.categoryId !== undefined
      && String(a.categoryId) === String(b.categoryId)) {
    result.reasons.push('类别一致（' + safe(a.categoryName) + '）');
    return 100;
  }
  const na = safe(a.categoryName);
  const nb = safe(b.categoryName);
  if (na === '' || nb === '') return 60;
  if (na === '其他' || nb === '其他') {
    result.reasons.push('类别相近（其中一方归入“其他”分类）');
    return 60;
  }
  if (COMPATIBLE_CATEGORIES.has(pairKey(na, nb))) {
    result.reasons.push('类别相近（' + na + ' 与 ' + nb + '）');
    return 60;
  }
  result.reasons.push('类别不同（' + na + ' / ' + nb + '）');
  return 20;
}

// --- P：地点相似度 --------------------------------------------------------

function placeScore(a, b, result) {
  const pa = simplifyPlace(a.place);
  const pb = simplifyPlace(b.place);
  if (pa === '' || pb === '') {
    result.reasons.push('地点信息缺失，已降权处理');
    return MISSING_FIELD_SCORE;
  }
  if (pa === pb) {
    result.reasons.push('地点相同（' + a.place + '）');
    return 100;
  }
  if (pa.includes(pb) || pb.includes(pa)) {
    result.reasons.push('地点接近（' + a.place + ' / ' + b.place + '）');
    return 85;
  }
  if (commonPrefixLength(pa, pb) >= SAME_AREA_PREFIX) {
    result.reasons.push('位于同一区域（' + a.place + ' / ' + b.place + '）');
    return 60;
  }
  result.reasons.push('地点不同（' + a.place + ' / ' + b.place + '）');
  return 20;
}

// --- T：时间接近程度 ------------------------------------------------------

function timeScore(a, b, result) {
  const ta = toDate(a.occurTime);
  const tb = toDate(b.occurTime);
  if (!ta || !tb) {
    result.reasons.push('时间信息缺失，已降权处理');
    return 45;
  }
  const hours = Math.floor(Math.abs(tb.getTime() - ta.getTime()) / 3600000);
  if (hours <= 6) {
    result.reasons.push('时间非常接近（相差约 ' + hours + ' 小时）');
    return 100;
  }
  if (hours <= 24) {
    result.reasons.push('时间接近（相差约 ' + hours + ' 小时）');
    return 85;
  }
  if (hours <= 72) {
    result.reasons.push('时间较接近（相差约 ' + Math.floor(hours / 24) + ' 天）');
    return 60;
  }
  if (hours <= 168) {
    result.reasons.push('时间间隔约 ' + Math.floor(hours / 24) + ' 天');
    return 35;
  }
  if (hours <= 336) {
    result.reasons.push('时间间隔约 ' + Math.floor(hours / 24) + ' 天');
    return 15;
  }
  result.reasons.push('时间间隔过大（超过 14 天）');
  return 0;
}

// --- D：描述相似度（文字关键词 + 标签） -----------------------------------

function descScore(a, b, result) {
  const keywordsA = extract(a.title, a.description);
  const keywordsB = extract(b.title, b.description);
  const textScore = jaccard(keywordsA, keywordsB);

  const tagsA = new Set((a.tags || []).filter((t) => !isBlank(t)));
  const tagsB = new Set((b.tags || []).filter((t) => !isBlank(t)));
  const hasTags = tagsA.size > 0 && tagsB.size > 0;
  const tagScore = hasTags ? jaccard(tagsA, tagsB) : 0;

  const commonTags = intersect(tagsA, tagsB);
  result.commonTags = commonTags;

  const hasText = keywordsA.size > 0 && keywordsB.size > 0;
  let combined;
  if (hasText && hasTags) {
    combined = (1 - TAG_WEIGHT_IN_DESC) * textScore + TAG_WEIGHT_IN_DESC * tagScore;
  } else if (hasText) {
    combined = textScore;
  } else if (hasTags) {
    combined = tagScore;
  } else {
    combined = 0;
  }

  if (commonTags.length > 0) {
    const shown = commonTags.length > 5
      ? commonTags.slice(0, 5).join('、') + ' 等'
      : commonTags.join('、');
    result.reasons.push('标签重合 ' + commonTags.length + ' 个：' + shown);
  }
  if (hasTags && tagScore >= 50) {
    result.reasons.push('标签相似度较高（' + Math.round(tagScore) + '%）');
  }
  if (hasText && textScore >= 40) {
    result.reasons.push('描述关键词重合度较高（' + Math.round(textScore) + '%）');
  }
  if (!hasText && !hasTags) {
    result.reasons.push('描述与标签信息不足，该维度得分较低');
  } else if (!hasTags) {
    result.reasons.push('未填写标签，匹配主要依赖文字描述');
  }
  return [round(textScore), round(tagScore), round(clamp(combined))];
}

// --- A：辅助特征匹配（颜色 / 品牌 / 型号） --------------------------------

function attrScore(a, b, result) {
  const colorConflict = isConflict(a.color, b.color);
  const brandConflict = isConflict(a.brand, b.brand);
  const modelConflict = isConflict(a.modelNo, b.modelNo);

  if (colorConflict) result.reasons.push('颜色不一致（' + a.color + ' / ' + b.color + '）');
  if (brandConflict) result.reasons.push('品牌不一致（' + a.brand + ' / ' + b.brand + '）');
  if (modelConflict) result.reasons.push('型号不一致');
  // 与原实现一致：仅颜色与品牌冲突会标记为「关键属性冲突」
  result.conflict = colorConflict || brandConflict;

  if (!colorConflict && isSameValue(a.color, b.color)) {
    result.reasons.push('颜色一致（' + a.color + '）');
  }
  if (!brandConflict && isSameValue(a.brand, b.brand)) {
    result.reasons.push('品牌一致（' + a.brand + '）');
  }
  if (!modelConflict && isSameValue(a.modelNo, b.modelNo)) {
    result.reasons.push('型号一致（' + a.modelNo + '）');
  }

  const color = fieldScore(a.color, b.color);
  const brand = fieldScore(a.brand, b.brand);
  const model = fieldScore(a.modelNo, b.modelNo);
  const anyConflict = colorConflict || brandConflict || modelConflict;
  if (!anyConflict
      && color === MISSING_FIELD_SCORE
      && brand === MISSING_FIELD_SCORE
      && model === MISSING_FIELD_SCORE) {
    result.reasons.push('颜色、品牌、型号均未填写，辅助特征无法比较，已降权处理');
  }
  return round(clamp(0.45 * color + 0.45 * brand + 0.10 * model));
}

// ---------------------------------------------------------------------------
// 对外入口
// ---------------------------------------------------------------------------

/**
 * 计算两条记录的综合匹配得分
 * @param {object} source    当前记录（MatchItem）
 * @param {object} candidate 候选记录（类型必须与 source 不同）
 * @param {object} weights   权重配置 {category, place, time, desc, attr}
 */
function score(source, candidate, weights) {
  const w = weights || DEFAULT_WEIGHTS;
  const result = newScore();

  result.categoryScore = categoryScore(source, candidate, result);
  result.placeScore = placeScore(source, candidate, result);
  result.timeScore = timeScore(source, candidate, result);

  const desc = descScore(source, candidate, result);
  result.textScore = desc[0];
  result.tagScore = desc[1];
  result.descScore = desc[2];

  result.attrScore = attrScore(source, candidate, result);

  let total = w.category * result.categoryScore
    + w.place * result.placeScore
    + w.time * result.timeScore
    + w.desc * result.descScore
    + w.attr * result.attrScore;

  if (result.conflict) {
    total = total * CONFLICT_PENALTY;
    result.reasons.push(
      '关键属性互相冲突，综合得分已按 ' + Math.round(CONFLICT_PENALTY * 100) + '% 降权'
    );
  }
  result.total = round(clamp(total));
  return result;
}

const DEFAULT_WEIGHTS = {
  category: 0.25,
  place: 0.20,
  time: 0.20,
  desc: 0.20,
  attr: 0.15
};

/**
 * 由信息记录构造算法输入对象
 * @param {object} post 信息记录（含 categoryName / tags）
 * @param {string[]} tagNames 标签名列表
 */
function toMatchItem(post, tagNames) {
  return {
    postId: post.id,
    categoryId: post.categoryId !== undefined ? post.categoryId : post.category_id,
    categoryName: post.categoryName !== undefined ? post.categoryName : post.category_name,
    postType: post.postType !== undefined ? post.postType : post.post_type,
    title: post.title,
    description: post.description,
    color: post.color,
    brand: post.brand,
    modelNo: post.modelNo !== undefined ? post.modelNo : post.model_no,
    place: post.place,
    occurTime: post.occurTime !== undefined ? post.occurTime : post.occur_time,
    tags: tagNames || []
  };
}

module.exports = {
  // 关键词工具
  normalize,
  extract,
  jaccard,
  intersect,
  STOP_WORDS,
  // 匹配引擎
  score,
  toMatchItem,
  toDate,
  round,
  clamp,
  simplifyPlace,
  DEFAULT_WEIGHTS,
  MISSING_FIELD_SCORE,
  CONFLICT_PENALTY,
  TAG_WEIGHT_IN_DESC,
  SAME_AREA_PREFIX,
  COMPATIBLE_CATEGORIES
};
