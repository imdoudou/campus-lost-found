'use strict';

/**
 * 认证与鉴权
 * ==========
 *
 * 与 Java 版保持一致：
 *   - 密码以 BCrypt 哈希存储，绝不保存明文；
 *   - 登录签发 JWT，后续请求通过 Authorization: Bearer <token> 携带；
 *   - 权限在后端强校验（不是前端隐藏菜单），未登录返回 401、角色不足返回 403。
 *
 * 关于 Cookie 兜底：
 *   部分托管环境的入口网关会剥离自定义请求头（Authorization 等），导致令牌无法到达应用，
 *   表现为「登录成功但之后的请求都是 401」。为此登录时额外下发同源会话 Cookie
 *   （HttpOnly + SameSite=Lax），浏览器对同源请求会自动携带，令牌识别因此不依赖自定义头。
 *   Cookie 与请求头二选一即可，原有 JWT 语义、有效期、权限规则完全不变。
 */

const bcrypt = require('bcryptjs');
const jwt = require('jsonwebtoken');
const { BizError } = require('./util');

/**
 * 签名密钥。
 *
 * 注意：这里刻意不使用通用名 JWT_SECRET。部分托管平台的运行环境会自行注入同名的
 * JWT_SECRET（且不同实例取值可能不同），一旦被覆盖，应用将无法校验自己刚签发的令牌，
 * 表现为「登录成功但后续请求全部 401」。因此改用专属变量名 CLF_JWT_SECRET 覆盖，
 * 未显式配置时回落到内置密钥，保证同一份代码在任意环境下签发的令牌都能自校验通过。
 */
const SECRET = process.env.CLF_JWT_SECRET
  || 'campus-lost-found-online-demo-secret-key-for-course-project';

/** 诊断用：密钥是否来自环境变量覆盖（不暴露密钥本身） */
const SECRET_FROM_ENV = Boolean(process.env.CLF_JWT_SECRET);

/** 诊断用：是否存在同名的通用环境变量（仅用于排障，不读取其值） */
const GENERIC_SECRET_ENV_PRESENT = Boolean(process.env.JWT_SECRET);

/** 令牌有效期（毫秒），与正式版配置一致：7 天 */
const EXPIRE_MS = 7 * 24 * 3600 * 1000;

const ROLE_USER = 'USER';
const ROLE_ADMIN = 'ADMIN';

function hashPassword(plain) {
  return bcrypt.hashSync(plain, 10);
}

function verifyPassword(plain, hash) {
  if (!hash) return false;
  try {
    return bcrypt.compareSync(plain, hash);
  } catch (e) {
    return false;
  }
}

/** 校验既有 BCrypt 哈希是否可用（启动自检用） */
function selfTest() {
  const h = hashPassword('selftest-pass');
  return verifyPassword('selftest-pass', h) && !verifyPassword('wrong', h);
}

/** 签发令牌 */
function signToken(user) {
  const payload = {
    uid: user.id,
    username: user.username,
    role: user.role
  };
  return jwt.sign(payload, SECRET, { expiresIn: Math.floor(EXPIRE_MS / 1000) });
}

/** 解析令牌，失败返回 null（对应 Java 版 JwtUtils.parse） */
function verifyToken(token) {
  if (!token) return null;
  try {
    const p = jwt.verify(token, SECRET);
    if (!p || !p.uid) return null;
    return {
      userId: Number(p.uid),
      username: p.username,
      role: p.role,
      isAdmin: p.role === ROLE_ADMIN
    };
  } catch (e) {
    return null;
  }
}

/** 会话 Cookie 名：用于携带令牌 */
const COOKIE_NAME = 'clf_token';

/** 解析 Cookie 头（不引入额外依赖，逻辑足够简单） */
function parseCookies(req) {
  const raw = req && req.headers ? req.headers['cookie'] : null;
  const out = {};
  if (!raw || typeof raw !== 'string') return out;
  for (const part of raw.split(';')) {
    const i = part.indexOf('=');
    if (i < 0) continue;
    const k = part.slice(0, i).trim();
    if (!k) continue;
    try {
      out[k] = decodeURIComponent(part.slice(i + 1).trim());
    } catch (e) {
      out[k] = part.slice(i + 1).trim();
    }
  }
  return out;
}

/** 判断当前请求是否走 HTTPS（容器内通常是反向代理转发，故需看 X-Forwarded-Proto） */
function isSecureReq(req) {
  if (req.secure) return true;
  const proto = req.headers ? req.headers['x-forwarded-proto'] : null;
  return typeof proto === 'string' && proto.split(',')[0].trim().toLowerCase() === 'https';
}

/**
 * 构造会话 Cookie。
 * 采用 HttpOnly 防止脚本读取；SameSite=Lax 保证同源页面跳转仍可携带。
 * 仅在 HTTPS 下追加 Secure，以免本地 http://127.0.0.1 调试时 Cookie 被浏览器丢弃。
 */
function buildAuthCookie(req, token) {
  const parts = [
    COOKIE_NAME + '=' + encodeURIComponent(token),
    'Path=/',
    'HttpOnly',
    'SameSite=Lax',
    'Max-Age=' + Math.floor(EXPIRE_MS / 1000)
  ];
  if (isSecureReq(req)) parts.push('Secure');
  return parts.join('; ');
}

/** 构造清除会话 Cookie 的指令 */
function buildClearCookie(req) {
  const parts = [COOKIE_NAME + '=', 'Path=/', 'HttpOnly', 'SameSite=Lax', 'Max-Age=0'];
  if (isSecureReq(req)) parts.push('Secure');
  return parts.join('; ');
}

/**
 * 收集请求中可能携带令牌的所有来源，按优先级排列：
 *   1. Authorization: Bearer xxx（正式版与前后端分离调试使用）
 *   2. token / x-auth-token 请求头
 *   3. 会话 Cookie（登录时下发，浏览器对同源请求自动携带）
 *   4. 查询参数 _t（仅用于排障，前端不使用，避免令牌写入访问日志）
 *
 * 为什么要返回「一组」而不是「一个」：
 *   部分托管平台的入口网关会用自己的令牌覆盖 Authorization 头（该令牌由平台签发，
 *   本服务无法校验）。若只取第一个来源，真实令牌会被这个无效值遮蔽，导致
 *   「登录成功但后续请求全部 401」。因此这里把所有可能来源都交给调用方逐个尝试验签。
 */
function extractTokenCandidates(req) {
  const headers = (req && req.headers) || {};
  const list = [];

  const authHeader = headers['authorization'] || headers['Authorization'];
  if (typeof authHeader === 'string' && authHeader.trim() !== '') {
    const m = authHeader.match(/^Bearer\s+(.+)$/i);
    list.push(m ? m[1].trim() : authHeader.trim());
  }

  for (const name of ['token', 'x-auth-token']) {
    const v = headers[name];
    if (typeof v === 'string' && v.trim() !== '') list.push(v.trim());
  }

  const cookie = parseCookies(req)[COOKIE_NAME];
  if (typeof cookie === 'string' && cookie.trim() !== '') list.push(cookie.trim());

  if (req && req.query && typeof req.query._t === 'string' && req.query._t.trim() !== '') {
    list.push(req.query._t.trim());
  }

  // 去重，保持优先级顺序
  return [...new Set(list)];
}

/** 取优先级最高的令牌（仅用于诊断展示，身份识别请用 resolveUser） */
function extractToken(req) {
  const list = extractTokenCandidates(req);
  return list.length > 0 ? list[0] : null;
}

/**
 * 逐个候选令牌尝试验签，返回第一个校验通过的用户身份。
 * 这样即使某个来源被网关覆盖成了无效值，其余来源仍能让身份识别成功。
 */
function resolveUser(req) {
  for (const token of extractTokenCandidates(req)) {
    const user = verifyToken(token);
    if (user) return user;
  }
  return null;
}

/**
 * 把令牌中的用户信息挂到请求上（无论接口是否公开）。
 * 公开接口也需要它，才能判断 ownerView（记录归属者本人）与 myApplied。
 */
function attachUser(req, res, next) {
  const user = resolveUser(req);
  if (user) req.user = user;
  next();
}

/**
 * 访问控制中间件。
 * @param {object} access {public: true} 无需登录；{auth: true} 需登录；{role: 'ADMIN'} 需指定角色
 */
function guard(access) {
  const acc = access || {};
  return function checkAccess(req, res, next) {
    if (acc.public) return next();
    if (!req.user) {
      return next(BizError.unauthorized('登录已失效，请重新登录'));
    }
    if (acc.role && req.user.role !== acc.role) {
      return next(BizError.forbidden('权限不足，仅管理员可操作'));
    }
    return next();
  };
}

module.exports = {
  SECRET,
  SECRET_FROM_ENV,
  GENERIC_SECRET_ENV_PRESENT,
  EXPIRE_MS,
  COOKIE_NAME,
  ROLE_USER,
  ROLE_ADMIN,
  hashPassword,
  verifyPassword,
  selfTest,
  signToken,
  verifyToken,
  parseCookies,
  isSecureReq,
  buildAuthCookie,
  buildClearCookie,
  extractToken,
  extractTokenCandidates,
  resolveUser,
  attachUser,
  guard
};
