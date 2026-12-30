'use strict';

/**
 * 算法一致性验证：把 Node 版算法与 Java 版真实输出逐项对比。
 * Java 版参考值来自正在运行的 Spring Boot 服务（http://127.0.0.1:8080）。
 */

const fs = require('fs');
const path = require('path');
const http = require('http');
const algo = require('../src/algorithm');

const SEED = JSON.parse(
  fs.readFileSync(path.join(__dirname, '..', 'src', 'seed_data.json'), 'utf8')
);

// ---- 构建索引 ----
const categories = new Map(SEED.item_category.map((c) => [c.id, c.name]));
const tagsById = new Map(SEED.item_tag.map((t) => [t.id, t]));
const tagRel = SEED.item_tag_rel;
const posts = new Map(SEED.item_post.map((p) => [p.id, p]));

function tagsOf(postId) {
  return tagRel
    .filter((r) => r.post_id === postId)
    .map((r) => tagsById.get(r.tag_id))
    .filter(Boolean)
    .map((t) => t.name);
}

function item(postId) {
  const p = posts.get(postId);
  if (!p) return null;
  return algo.toMatchItem(
    {
      id: p.id,
      categoryId: p.category_id,
      categoryName: categories.get(p.category_id) || null,
      postType: p.post_type,
      title: p.title,
      description: p.description,
      color: p.color,
      brand: p.brand,
      modelNo: p.model_no,
      place: p.place,
      occurTime: p.occur_time
    },
    tagsOf(postId)
  );
}

// ---- 从 Java 服务取参考值 ----
function httpJson(pathname) {
  return new Promise((resolve, reject) => {
    const req = http.get({ host: '127.0.0.1', port: 8080, path: pathname }, (res) => {
      let body = '';
      res.setEncoding('utf8');
      res.on('data', (c) => (body += c));
      res.on('end', () => {
        try {
          resolve(JSON.parse(body));
        } catch (e) {
          reject(new Error('解析失败: ' + body.slice(0, 200)));
        }
      });
    });
    req.on('error', reject);
    req.setTimeout(8000, () => req.destroy(new Error('超时')));
  });
}

function login(username, password) {
  return new Promise((resolve, reject) => {
    const payload = JSON.stringify({ username, password });
    const req = http.request(
      {
        host: '127.0.0.1', port: 8080, path: '/api/auth/login', method: 'POST',
        headers: {
          'Content-Type': 'application/json',
          'Content-Length': Buffer.byteLength(payload)
        }
      },
      (res) => {
        let body = '';
        res.setEncoding('utf8');
        res.on('data', (c) => (body += c));
        res.on('end', () => {
          const j = JSON.parse(body);
          if (j.code === 200) resolve(j.data.token);
          else reject(new Error('登录失败: ' + j.msg));
        });
      }
    );
    req.on('error', reject);
    req.write(payload);
    req.end();
  });
}

function httpJsonAuth(pathname, token) {
  return new Promise((resolve, reject) => {
    const req = http.get(
      { host: '127.0.0.1', port: 8080, path: pathname, headers: { Authorization: 'Bearer ' + token } },
      (res) => {
        let body = '';
        res.setEncoding('utf8');
        res.on('data', (c) => (body += c));
        res.on('end', () => {
          try {
            resolve(JSON.parse(body));
          } catch (e) {
            reject(new Error('解析失败: ' + body.slice(0, 200)));
          }
        });
      }
    );
    req.on('error', reject);
  });
}

let pass = 0;
let fail = 0;

function eq(name, got, want, tol) {
  const t = tol === undefined ? 0 : tol;
  const ok = Math.abs(Number(got) - Number(want)) <= t;
  console.log('[%s] %s  本版=%s  参考=%s', ok ? 'PASS' : 'FAIL', name, got, want);
  if (ok) pass++;
  else fail++;
  return ok;
}

async function main() {
  console.log('='.repeat(72));
  console.log('算法一致性验证（Node 版 vs Java 版真实输出）');
  console.log('='.repeat(72));

  // ---------- 1. 单对记录：1 <-> 10 ----------
  console.log('\n--- 1. 核心样例：记录 1 与记录 10 ---');
  const s = algo.score(item(1), item(10));
  console.log('  维度分: 类别=%s 地点=%s 时间=%s 描述=%s 属性=%s',
    s.categoryScore, s.placeScore, s.timeScore, s.descScore, s.attrScore);
  console.log('  分项  : 文字=%s 标签=%s', s.textScore, s.tagScore);
  console.log('  共同标签: %s', JSON.stringify(s.commonTags));
  console.log('  原因:');
  for (const r of s.reasons) console.log('    · ' + r);

  let ref = null;
  let refEval = null;
  let token = null;
  try {
    ref = (await httpJson('/api/post/candidates/1')).data || [];
    token = await login('admin', 'admin123');
    refEval = (await httpJsonAuth('/api/match/evaluate', token)).data;
  } catch (e) {
    console.log('\n  ⚠ 无法连接 Java 服务（%s），仅做自洽校验', e.message);
  }

  if (ref && ref.length) {
    const top = ref[0];
    console.log('\n  与 Java 版对比（Java 的首位候选 id=%s）:', top.candidate.id);
    eq('  candidate.id', top.candidate.id, 10);
    eq('  score', s.total, top.score, 0.001);
    eq('  categoryScore', s.categoryScore, top.categoryScore, 0.001);
    eq('  placeScore', s.placeScore, top.placeScore, 0.001);
    eq('  timeScore', s.timeScore, top.timeScore, 0.001);
    eq('  descScore', s.descScore, top.descScore, 0.001);
    eq('  attrScore', s.attrScore, top.attrScore, 0.001);
    eq('  textScore', s.textScore, top.textScore, 0.001);
    eq('  tagScore', s.tagScore, top.tagScore, 0.001);
    eq('  commonTags 数', s.commonTags.length, (top.commonTags || []).length);
    eq('  reasons 数', s.reasons.length, (top.reasons || []).length);
    const sameReasons = JSON.stringify(s.reasons) === JSON.stringify(top.reasons);
    console.log('[%s]   可解释原因文案完全一致', sameReasons ? 'PASS' : 'FAIL');
    if (sameReasons) pass++; else fail++;
  }

  // ---------- 2. 全部候选列表对比 ----------
  if (ref) {
    console.log('\n--- 2. 记录 1 的完整候选列表 ---');
    const myTop = [];
    const pool = SEED.item_post.filter(
      (p) => p.post_type === 'FOUND' && p.status === 'APPROVED' && p.claim_status !== 'FINISHED' && p.id !== 1
    );
    for (const p of pool) {
      const sc = algo.score(item(1), item(p.id));
      if (sc.total >= 60) myTop.push({ id: p.id, score: sc.total });
    }
    myTop.sort((x, y) => y.score - x.score);
    const refList = ref.map((r) => ({ id: r.candidate.id, score: r.score }));
    console.log('  本版: %s', JSON.stringify(myTop));
    console.log('  参考: %s', JSON.stringify(refList));
    const same = JSON.stringify(myTop) === JSON.stringify(refList);
    console.log('[%s]   候选集合与排序完全一致', same ? 'PASS' : 'FAIL');
    if (same) pass++; else fail++;
  }

  // ---------- 3. 评估指标对比 ----------
  console.log('\n--- 3. 匹配效果评估（11 组人工标注）---');
  const truths = SEED.match_ground_truth;
  const THRESHOLD = 60;
  let tp = 0, fp = 0, fn = 0, tn = 0, positive = 0;
  const rows = [];
  for (const t of truths) {
    const a = item(t.lost_post_id);
    const b = item(t.found_post_id);
    const sc = (a && b) ? algo.score(a, b).total : 0;
    const predicted = sc >= THRESHOLD;
    const actual = t.label === 1;
    if (actual) positive++;
    if (predicted && actual) tp++;
    else if (predicted) fp++;
    else if (actual) fn++;
    else tn++;
    rows.push({ lost: t.lost_post_id, found: t.found_post_id, label: t.label, score: sc, predicted, correct: predicted === actual });
  }
  const total = truths.length;
  const r2 = (v) => Math.round(v * 100) / 100;
  const safeDiv = (n, d) => (d === 0 ? 0 : r2((n * 100) / d));
  const accuracy = total === 0 ? 0 : r2(((tp + tn) * 100) / total);
  const precision = safeDiv(tp, tp + fp);
  const recall = safeDiv(tp, tp + fn);
  const p = precision / 100, rr = recall / 100;
  const f1 = p + rr === 0 ? 0 : r2(((2 * p * rr) / (p + rr)) * 100);

  console.log('  标注对数=%d 正例=%d  TP=%d FP=%d FN=%d TN=%d', total, positive, tp, fp, fn, tn);
  console.log('  准确率=%s 精确率=%s 召回率=%s F1=%s', accuracy, precision, recall, f1);
  console.log('  明细:');
  for (const row of rows) {
    console.log('    (%d,%d) label=%d score=%s 预测=%s 正确=%s',
      row.lost, row.found, row.label, row.score, row.predicted, row.correct);
  }

  if (refEval) {
    eq('  totalPairs', total, refEval.totalPairs);
    eq('  positivePairs', positive, refEval.positivePairs);
    eq('  truePositive', tp, refEval.truePositive);
    eq('  falsePositive', fp, refEval.falsePositive);
    eq('  falseNegative', fn, refEval.falseNegative);
    eq('  trueNegative', tn, refEval.trueNegative);
    eq('  accuracy', accuracy, refEval.accuracy, 0.001);
    eq('  precision', precision, refEval.precision, 0.001);
    eq('  recall', recall, refEval.recall, 0.001);
    eq('  f1', f1, refEval.f1, 0.001);
  }

  // ---------- 4. 关键词提取抽样 ----------
  console.log('\n--- 4. 关键词提取抽样 ---');
  const kw = algo.extract('在图书馆丢了黑色小米蓝牙耳机', '10 月 8 日下午在图书馆三楼自习区丢失，耳机盒有划痕，上面贴了校徽贴纸。');
  console.log('  关键词(%d 个): %s', kw.size, JSON.stringify([...kw]));

  console.log('\n' + '='.repeat(72));
  console.log('结果: %d 通过 / %d 失败', pass, fail);
  if (fail > 0) process.exitCode = 1;
}

main().catch((e) => {
  console.error('验证异常:', e);
  process.exitCode = 1;
});
