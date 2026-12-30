'use strict';

/**
 * 校园失物招领平台 —— 公网在线演示版
 * ==================================
 *
 * 单端口服务：同一端口同时提供
 *   1. 前端构建产物（Vue 3 SPA）
 *   2. REST 接口（/api/**）
 *   3. 上传的图片静态资源（/uploads/**）
 *
 * 与本地正式版的区别：正式版为 Spring Boot 3.5 + MySQL 8 的前后端分离架构；
 * 本文件是把同一套接口契约与同一套匹配算法移植到 Node.js 单进程内，
 * 存储改为项目内 JSON 文件，以便部署到只提供「一个 HTTP 端口」的沙箱环境。
 * 两者接口路径、请求响应结构、业务规则与算法结果完全一致。
 */

const express = require('express');
const fs = require('fs');
const path = require('path');

const config = require('./src/config');
const store = require('./src/store');
const util = require('./src/util');
const auth = require('./src/auth');
const algorithm = require('./src/algorithm');
const buildRouter = require('./src/routes');

// ---------------------------------------------------------------------------
// 数据初始化
// ---------------------------------------------------------------------------
const { fresh } = store.load();

// ---------------------------------------------------------------------------
// 服务装配
// ---------------------------------------------------------------------------
const notification = require('./src/services/notification')({ store });
const opLog = require('./src/services/oplog')({ store });
const user = require('./src/services/user')({ store, auth, util });
const base = require('./src/services/base')({ store });
const claim = require('./src/services/claim')({ store, util, notification, opLog });

// post 与 match 互相依赖（审核通过后触发生成候选匹配），用 registry 化解构造顺序
const registry = {};
const post = require('./src/services/post')({
  store, util, notification, opLog, claim, registry
});
const match = require('./src/services/match')({ store, config, notification, post, user });
registry.match = match;

const clue = require('./src/services/clue')({ store, util, notification });
const statistics = require('./src/services/statistics')({ store, base, user });
const fileService = require('./src/services/file')({ config, store });

const services = { user, post, match, claim, clue, notification, opLog, base, statistics, file: fileService };

const app = express();
app.set('trust proxy', true);
app.disable('x-powered-by');

// 请求体解析（与 Spring 的默认上限接近）
app.use(express.json({ limit: '2mb' }));
app.use(express.urlencoded({ extended: true, limit: '2mb' }));

// 识别令牌身份（公开接口也需要，用于判断 ownerView / myApplied）
app.use('/api', auth.attachUser);

// REST 接口
app.use(buildRouter({ services, config, store, algorithm }));

// 上传的图片
app.use('/uploads', express.static(config.upload.dir, { fallthrough: true, maxAge: '7d' }));

// 前端静态资源
const hasPublic = fs.existsSync(path.join(config.publicDir, 'index.html'));
if (hasPublic) {
  app.use(express.static(config.publicDir, { index: 'index.html' }));
  // SPA 兜底：非 /api、非 /uploads、非 /assets 的「无扩展名」路径返回 index.html。
  // 带扩展名的请求是静态资源，缺失时必须按 404 处理——
  // 否则浏览器会把返回的 HTML 当作 JS/CSS 解析，报出与真实原因无关的脚本错误。
  app.get(/^\/(?!api\/|uploads\/|assets\/).*/, (req, res, next) => {
    if (path.extname(req.path) !== '') return next();
    return res.sendFile(path.join(config.publicDir, 'index.html'));
  });
} else {
  app.get('/', (req, res) => {
    res.type('html').send(
      '<h3>前端构建产物缺失</h3>'
      + '<p>请先在 frontend 目录执行构建，并把 dist 内容复制到 online/public。</p>'
      + '<p>接口仍可直接访问，例如 <a href="/api/probe/ping">/api/probe/ping</a>。</p>'
    );
  });
}

// ---------------------------------------------------------------------------
// 统一异常处理：HTTP 状态恒为 200，业务状态放在响应体 code 中（与正式版一致）
// ---------------------------------------------------------------------------
// eslint-disable-next-line no-unused-vars
app.use((err, req, res, next) => {
  if (err instanceof util.BizError) {
    return res.json(util.R.fail(err.code, err.message));
  }
  // multer 上传相关错误
  if (err && err.code === 'LIMIT_FILE_SIZE') {
    return res.json(util.R.fail(400, '上传文件过大，单个文件不能超过 5MB'));
  }
  if (err && err.name === 'MulterError') {
    return res.json(util.R.fail(400, '文件上传失败：' + err.message));
  }
  // 请求体 JSON 解析失败
  if (err && (err.type === 'entity.parse.failed' || err instanceof SyntaxError)) {
    return res.json(util.R.fail(400, '请求体格式不正确：' + err.message));
  }
  console.error('[error]', err);
  return res.json(util.R.fail(500, '系统内部错误：' + (err && err.message ? err.message : '未知错误')));
});

// 未匹配任何路由
// 接口路径沿用正式版约定：HTTP 200 + 响应体 code=404；
// 静态资源路径返回真正的 HTTP 404，避免把 HTML 当作脚本/CSS 返回给浏览器。
app.use((req, res) => {
  if (req.path.startsWith('/api')) {
    return res.json(util.R.fail(404, '接口不存在：' + req.method + ' ' + req.originalUrl));
  }
  return res.status(404).type('text/plain; charset=utf-8').send('404 Not Found: ' + req.path);
});

// ---------------------------------------------------------------------------
// 启动
// ---------------------------------------------------------------------------
function startupCheck() {
  const problems = [];

  // 1. BCrypt 可用性（登录功能的基础）
  if (!auth.selfTest()) problems.push('BCrypt 自检未通过');

  // 2. 种子数据完整性
  if (store.count('item_post') === 0) problems.push('信息数据为空');
  if (store.count('sys_user') === 0) problems.push('用户数据为空');
  if (store.count('match_ground_truth') === 0) problems.push('人工标注评测集为空');

  // 3. 核心算法自检：记录 1 与记录 10 的匹配分应为 91.4
  try {
    const m = match.loadMatchItem(1);
    const c = match.loadMatchItem(10);
    if (m && c) {
      const sc = algorithm.score(m, c, config.match.weights);
      if (Math.abs(sc.total - 91.4) > 0.001) {
        problems.push('算法自检偏差：记录1与记录10得分=' + sc.total + '，期望 91.4');
      }
    } else {
      problems.push('算法自检跳过：记录 1 或 10 不存在');
    }
  } catch (e) {
    problems.push('算法自检异常：' + e.message);
  }

  // 4. 上传目录可写
  try {
    const dir = path.resolve(config.upload.dir);
    if (!fs.existsSync(dir)) fs.mkdirSync(dir, { recursive: true });
    const probe = path.join(dir, '.write-probe');
    fs.writeFileSync(probe, 'ok');
    fs.unlinkSync(probe);
  } catch (e) {
    problems.push('上传目录不可写：' + e.message);
  }

  // 5. 数据目录可写
  try {
    store.save();
  } catch (e) {
    problems.push('数据文件不可写：' + e.message);
  }

  return problems;
}

const problems = startupCheck();

const server = app.listen(config.port, config.host, () => {
  const mode = hasPublic ? '前端 + 接口（单端口）' : '仅接口';
  console.log('='.repeat(64));
  console.log('  校园失物招领平台 · 在线演示版');
  console.log('='.repeat(64));
  console.log('  监听地址 : http://%s:%d', config.host, config.port);
  console.log('  运行模式 : %s', mode);
  console.log('  存储方式 : 项目内 JSON 文件（%s）',
    fresh ? '首次启动，已由种子数据初始化' : '已载入既有数据');
  console.log('  数据规模 : 用户 %d / 信息 %d / 标签 %d / 标注 %d / 匹配 %d',
    store.count('sys_user'), store.count('item_post'), store.count('item_tag'),
    store.count('match_ground_truth'), store.count('match_record'));
  console.log('  匹配参数 : 阈值 %d，TopN %d，权重 %s',
    config.match.threshold, config.match.topN, JSON.stringify(config.match.weights));
  if (problems.length === 0) {
    console.log('  自检结果 : 全部通过');
  } else {
    console.log('  自检结果 : 存在 %d 项问题', problems.length);
    for (const p of problems) console.log('    ! ' + p);
  }
  console.log('='.repeat(64));
});

process.on('SIGTERM', () => {
  console.log('[server] 收到 SIGTERM，正在关闭…');
  server.close(() => process.exit(0));
});

module.exports = app;
