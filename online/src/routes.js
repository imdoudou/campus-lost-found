'use strict';

/**
 * 路由层：与 Java 版 Controller 一一对应
 * ======================================
 *
 * 权限约定（后端强校验，不依赖前端隐藏菜单）：
 *   public  公开，无需登录（若携带有效令牌仍会识别身份，用于判断 ownerView）
 *   auth    需要登录
 *   role    需要指定角色（本项目仅 ADMIN）
 */

const express = require('express');
const crypto = require('crypto');
const jwt = require('jsonwebtoken');
const multer = require('multer');
const { R, BizError } = require('./util');
const {
  attachUser, guard, buildAuthCookie, buildClearCookie, parseCookies,
  extractTokenCandidates, SECRET, SECRET_FROM_ENV, GENERIC_SECRET_ENV_PRESENT
} = require('./auth');

/** 进程启动标识：用于判断请求是否落在同一实例上（排障用，不承载业务语义） */
const BOOT_ID = crypto.randomBytes(6).toString('hex');

/** 令牌的单向指纹，用于确认「送达应用的值」是否等于「客户端发出的值」 */
function fingerprint(text) {
  return crypto.createHash('sha256').update(String(text)).digest('hex').slice(0, 12);
}

module.exports = function buildRouter(ctx) {
  const { services, config, store, algorithm } = ctx;
  const { user, post, match, claim, clue, notification, opLog, base, statistics, file } = services;

  const router = express.Router();

  // 上传：先收入内存，再由业务层做魔数校验与落盘
  const upload = multer({
    storage: multer.memoryStorage(),
    limits: { fileSize: config.upload.maxSize }
  });

  /** 统一包装：注入用户身份、执行访问控制、捕获异常 */
  function handle(method, path, access, handler) {
    router[method](path, guard(access), async (req, res, next) => {
      try {
        const result = await handler(req, res);
        if (result && typeof result === 'object' && 'code' in result && 'msg' in result) {
          return res.json(result); // 处理器已自行构造响应（用于自定义提示语）
        }
        return res.json(R.ok(result === undefined ? null : result));
      } catch (e) {
        return next(e);
      }
    });
  }

  const pub = (m, p, h) => handle(m, p, { public: true }, h);
  const auth = (m, p, h) => handle(m, p, {}, h);
  const admin = (m, p, h) => handle(m, p, { role: 'ADMIN' }, h);

  // ------------------------------------------------------------------
  // 一、认证 /api/auth
  // ------------------------------------------------------------------
  pub('post', '/api/auth/register', (req) => {
    user.register(req.body || {});
    return R.okMsg('注册成功，请登录', null);
  });
  pub('post', '/api/auth/login', (req, res) => {
    const data = user.login(req.body || {});
    // 同时下发会话 Cookie：托管网关可能剥离 Authorization 头，Cookie 保证身份可被识别
    res.setHeader('Set-Cookie', buildAuthCookie(req, data.token));
    return R.okMsg('登录成功', data);
  });
  auth('get', '/api/auth/me', (req) => user.safe(user.getById(req.user.userId)));
  auth('post', '/api/auth/logout', (req, res) => {
    res.setHeader('Set-Cookie', buildClearCookie(req));
    return R.okMsg('已退出登录', null);
  });

  // ------------------------------------------------------------------
  // 二、用户 /api/user
  // ------------------------------------------------------------------
  auth('get', '/api/user/profile', (req) => user.safe(user.getById(req.user.userId)));
  auth('put', '/api/user/profile', (req) =>
    R.okMsg('资料已更新', user.updateProfile(req.user.userId, req.body || {})));
  auth('put', '/api/user/password', (req) => {
    user.changePassword(req.user.userId, req.body || {});
    return R.okMsg('密码修改成功，请使用新密码重新登录', null);
  });

  // ------------------------------------------------------------------
  // 三、基础数据：类别 / 标签
  // ------------------------------------------------------------------
  pub('get', '/api/category/list', (req) =>
    base.categoryList(req.query.onlyEnabled === undefined ? true : req.query.onlyEnabled !== 'false'));
  admin('post', '/api/category', (req) => {
    base.categorySave(req.body || {});
    return R.okMsg('保存成功', null);
  });
  admin('delete', '/api/category/:id', (req) => {
    base.categoryDelete(req.params.id);
    return R.okMsg('删除成功', null);
  });

  pub('get', '/api/tag/list', (req) =>
    base.tagList(req.query.onlyEnabled === undefined ? true : req.query.onlyEnabled !== 'false',
      req.query.group));
  admin('post', '/api/tag', (req) => {
    base.tagSave(req.body || {});
    return R.okMsg('保存成功', null);
  });
  admin('delete', '/api/tag/:id', (req) => {
    base.tagDelete(req.params.id);
    return R.okMsg('删除成功', null);
  });
  // 发布信息时用户自填标签：登录即可调用，标签库没有就自动建档
  auth('post', '/api/tag/custom', (req) =>
    R.okMsg('标签已添加', base.tagCreateCustom(req.body || {})));

  // ------------------------------------------------------------------
  // 四、信息模块 /api/post（★ 核心）
  // ------------------------------------------------------------------
  pub('get', '/api/post/list', (req) => post.list(req.query, req.user));
  pub('get', '/api/post/detail/:id', (req) => post.detail(req.params.id, req.user, true));
  auth('post', '/api/post', (req) => post.save(req.body || {}, req.user));
  auth('put', '/api/post', (req) => post.save(req.body || {}, req.user));
  auth('get', '/api/post/my', (req) => post.myPosts(req.query, req.user));
  auth('put', '/api/post/:id/withdraw', (req) => {
    post.withdraw(req.params.id, req.user);
    return R.okMsg('已撤回', null);
  });
  auth('delete', '/api/post/:id', (req) => {
    post.remove(req.params.id, req.user);
    return R.okMsg('删除成功', null);
  });
  admin('put', '/api/post/audit', (req) => {
    post.audit(req.body || {}, req.user);
    return R.okMsg('审核完成', null);
  });
  pub('get', '/api/post/candidates/:id', (req) => match.candidates(req.params.id, req.user));
  pub('get', '/api/post/match-history/:id', (req) => match.history(req.params.id));
  pub('get', '/api/post/clues/:id', (req) => clue.listByPost(req.params.id, req.user));

  // ------------------------------------------------------------------
  // 五、匹配模块 /api/match
  // ------------------------------------------------------------------
  admin('get', '/api/match/evaluate', () => match.evaluate());

  // ------------------------------------------------------------------
  // 六、认领模块 /api/claim
  // ------------------------------------------------------------------
  auth('post', '/api/claim', (req) => claim.apply(req.body || {}, req.user));
  auth('put', '/api/claim/audit', (req) => {
    claim.audit(req.body || {}, req.user);
    return R.okMsg('审核完成', null);
  });
  auth('put', '/api/claim/:id/cancel', (req) => {
    claim.cancel(req.params.id, req.user);
    return R.okMsg('已撤销申请', null);
  });
  auth('get', '/api/claim/list', (req) => claim.page(req.query, req.user));
  auth('get', '/api/claim/active/:postId', (req) => claim.activeClaims(req.params.postId, req.user));

  // ------------------------------------------------------------------
  // 七、线索模块 /api/clue
  // ------------------------------------------------------------------
  auth('post', '/api/clue', (req) => clue.create(req.body || {}, req.user));
  pub('get', '/api/clue/list/:postId', (req) => clue.listByPost(req.params.postId, req.user));
  auth('get', '/api/clue/my', (req) => clue.myClues(req.user));
  admin('delete', '/api/clue/:id', (req) => {
    clue.remove(req.params.id);
    return R.okMsg('删除成功', null);
  });

  // ------------------------------------------------------------------
  // 八、通知模块 /api/notification
  // ------------------------------------------------------------------
  auth('get', '/api/notification/list', (req) =>
    notification.page(req.user.userId, req.query));
  auth('get', '/api/notification/unread-count', (req) =>
    notification.countUnread(req.user.userId));
  auth('put', '/api/notification/:id/read', (req) => {
    notification.markRead(req.params.id, req.user.userId);
    return R.okMsg('已标记为已读', null);
  });
  auth('put', '/api/notification/read-all', (req) => {
    notification.markAllRead(req.user.userId);
    return R.okMsg('全部标记为已读', null);
  });
  auth('delete', '/api/notification/:id', (req) => {
    notification.remove(req.params.id, req.user.userId);
    return R.okMsg('删除成功', null);
  });

  // ------------------------------------------------------------------
  // 九、公告模块 /api/announcement
  // ------------------------------------------------------------------
  pub('get', '/api/announcement/list', (req) => base.announcementList(req.query.limit));
  pub('get', '/api/announcement/detail/:id', (req) => base.announcementDetail(req.params.id));
  admin('get', '/api/announcement/page', (req) => base.announcementPage(req.query));
  admin('post', '/api/announcement', (req) => {
    base.announcementSave(req.body || {}, req.user);
    return R.okMsg('保存成功', null);
  });
  admin('put', '/api/announcement/:id/status', (req) => {
    base.announcementUpdateStatus(req.params.id, req.query.status);
    return R.okMsg('状态已更新', null);
  });
  admin('delete', '/api/announcement/:id', (req) => {
    base.announcementDelete(req.params.id);
    return R.okMsg('删除成功', null);
  });

  // ------------------------------------------------------------------
  // 十、文件上传 /api/file
  // ------------------------------------------------------------------
  router.post('/api/file/upload', guard({}), upload.single('file'), (req, res, next) => {
    try {
      if (!req.file) throw new BizError('请选择要上传的图片文件', 400);
      const saved = file.uploadImage(req.file.buffer);
      return res.json(R.okMsg('上传成功', { path: saved.url, url: saved.url }));
    } catch (e) {
      return next(e);
    }
  });

  // ------------------------------------------------------------------
  // 十一、后台管理 /api/admin
  // ------------------------------------------------------------------
  admin('get', '/api/admin/users', (req) => user.adminPage(req.query));
  admin('put', '/api/admin/users/:id/status', (req) => {
    user.updateStatus(req.params.id, req.query.status, req.user.userId);
    return R.okMsg('状态已更新', null);
  });
  admin('put', '/api/admin/users/:id/role', (req) => {
    user.updateRole(req.params.id, req.query.role, req.user.userId);
    return R.okMsg('角色已更新', null);
  });
  admin('put', '/api/admin/users/:id/reset-password', (req) => {
    user.resetPassword(req.params.id);
    return R.okMsg('密码已重置为默认密码', null);
  });
  admin('get', '/api/admin/logs', (req) => opLog.page(req.query));
  // 后台待办数量：侧边栏红点轮询用
  admin('get', '/api/admin/todo-count', () => statistics.todoCount());
  admin('get', '/api/admin/statistics/overview', () => statistics.overview());
  admin('get', '/api/admin/statistics/charts', () => statistics.charts());

  // 重置演示数据：把存储恢复为 seed_data.json 的初始内容。
  // 在线演示环境多人共用同一份数据，此接口便于演示前恢复到干净状态（仅管理员可调用）。
  admin('post', '/api/admin/reset', () => {
    store.reset();
    return R.okMsg('演示数据已重置为初始状态', null);
  });

  // ------------------------------------------------------------------
  // 十二、健康检查 /api/probe
  // ------------------------------------------------------------------
  pub('get', '/api/probe/ping', () => ({
    service: 'campus-lost-found-online',
    runtime: 'Node.js ' + process.version,
    dbProduct: 'JSON 文件存储（在线演示版）',
    dbVersion: '内置存储层 1.0',
    dbOk: true,
    posts: store.count('item_post'),
    users: store.count('sys_user'),
    upstream: 'campus-lost-found (Spring Boot 3.5 + MySQL 8)'
  }));

  // 供调试：算法自检
  pub('get', '/api/probe/algorithm', () => ({
    weights: config.match.weights,
    threshold: config.match.threshold,
    topN: config.match.topN,
    threshold_check: algorithm.MISSING_FIELD_SCORE,
    keyword_sample: [...algorithm.extract(
      '在图书馆丢了黑色小米蓝牙耳机',
      '10 月 8 日下午在图书馆三楼自习区丢失，耳机盒有划痕，上面贴了校徽贴纸。'
    )].slice(0, 40)
  }));

  /**
   * 供调试：回显「请求到达应用时」携带了哪些身份信息。
   * 只返回布尔值、长度与单向指纹，不回显令牌原文，避免泄漏凭据。
   * 用途：判断托管网关是否转发/改写了 Authorization 等自定义请求头。
   */
  pub('get', '/api/probe/echo', (req) => {
    const info = {
      hasAuthorizationHeader: typeof req.headers['authorization'] === 'string',
      hasTokenHeader: typeof req.headers['token'] === 'string',
      hasXAuthTokenHeader: typeof req.headers['x-auth-token'] === 'string',
      hasCookieHeader: typeof req.headers['cookie'] === 'string',
      cookieNames: Object.keys(parseCookies(req)),
      hasQueryToken: typeof req.query._t === 'string',
      // 应用是否已据此识别出登录用户（true 表示令牌成功送达并通过校验）
      identified: Boolean(req.user),
      identifiedUser: req.user ? req.user.username : null,
      identifiedRole: req.user ? req.user.role : null,
      // 运行时信息：判断请求是否落在同一个进程实例上
      pid: process.pid,
      bootId: BOOT_ID,
      uptimeSec: Math.round(process.uptime()),
      // 签名密钥来源（只报布尔值，不暴露密钥）
      secretFromOwnEnv: SECRET_FROM_ENV,
      genericSecretEnvPresent: GENERIC_SECRET_ENV_PRESENT
    };

    // 各来源令牌到达应用后的形态：长度、分段数、单向指纹，以及能否通过验签
    const candidates = extractTokenCandidates(req);
    const token = candidates.length > 0 ? candidates[0] : null;
    info.tokenLength = token ? token.length : 0;
    info.tokenFingerprint = token ? fingerprint(token) : null;
    info.tokenSegments = token ? token.split('.').length : 0;
    info.tokenSources = candidates.map((t) => {
      let valid = false;
      let err = null;
      try {
        const p = jwt.verify(t, SECRET);
        valid = Boolean(p && p.uid);
      } catch (e) {
        err = e.name + ': ' + e.message;
      }
      return { fingerprint: fingerprint(t), length: t.length, valid, error: err };
    });
    info.validSourceCount = info.tokenSources.filter((s) => s.valid).length;
    info.verifyError = null;
    if (token) {
      try {
        const p = jwt.verify(token, SECRET);
        info.verifyOk = true;
        info.payloadUid = p.uid === undefined ? null : String(p.uid);
      } catch (e) {
        info.verifyOk = false;
        info.verifyError = e.name + ': ' + e.message;
        // 未经校验地解出载荷：其中可能包含网关自身的令牌声明，仅管理员可见
        if (req.user && req.user.role === 'ADMIN') {
          try {
            const seg = token.split('.');
            if (seg.length === 3) {
              info.payloadRaw = JSON.parse(Buffer.from(seg[1], 'base64url').toString('utf8'));
            }
          } catch (e2) {
            info.payloadRaw = '无法解析';
          }
        }
      }
    }
    return info;
  });

  return router;
};
