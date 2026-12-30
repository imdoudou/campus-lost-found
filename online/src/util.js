'use strict';

/**
 * 通用工具：统一响应体、业务异常、校验辅助
 * 与 Java 版保持一致：所有响应均为 HTTP 200，业务状态通过响应体中的 code 表达。
 */

/** 业务异常（对应 Java 版 BusinessException） */
class BizError extends Error {
  constructor(message, code) {
    super(message);
    this.name = 'BizError';
    // 与 Java 版一致：普通业务校验失败默认 400，而非 500
    this.code = code === undefined || code === null ? 400 : code;
  }

  static unauthorized(message) {
    return new BizError(message || '登录已失效，请重新登录', 401);
  }

  static forbidden(message) {
    return new BizError(message || '权限不足，仅管理员可操作', 403);
  }

  static notFound(message) {
    return new BizError(message || '资源不存在', 404);
  }
}

/** 统一响应体 */
const R = {
  ok(data) {
    return { code: 200, msg: '操作成功', data: data === undefined ? null : data };
  },
  okMsg(msg, data) {
    return { code: 200, msg, data: data === undefined ? null : data };
  },
  fail(code, msg) {
    return { code: code || 500, msg: msg || '操作失败', data: null };
  }
};

/** 分页结果（对应 Java 版 PageResult） */
function pageResult(records, total, page, size) {
  return { total, page, size, records };
}

/** 归一化分页参数：页码最小 1，每页条数 1..50 */
function normalizePaging(page, size) {
  let p = Number(page);
  let s = Number(size);
  if (!Number.isFinite(p) || p < 1) p = 1;
  if (!Number.isFinite(s) || s < 1) s = 10;
  if (s > 50) s = 50;
  return { page: p, size: s };
}

/** 在内存数组中分页 */
function paginate(rows, page, size) {
  const start = (page - 1) * size;
  return rows.slice(start, start + size);
}

// ---------------------------------------------------------------------------
// 校验辅助（对应 Java 版 DTO 上的 Bean Validation 注解）
// ---------------------------------------------------------------------------

function isBlank(v) {
  return v === null || v === undefined || String(v).trim() === '';
}

/** 必填校验 */
function required(value, message) {
  if (isBlank(value)) throw new BizError(message, 400);
  return String(value).trim();
}

/**
 * 长度校验。先做必填判断，再做长度区间判断，最后返回去空格后的值。
 * 与原实现一致：字符串长度按 UTF-16 码元计（中文每字算 1）。
 */
function str(value, label, min, max, message) {
  const v = isBlank(value) ? '' : String(value).trim();
  if (v === '') {
    if (min !== undefined && min > 0) throw new BizError(label + '不能为空', 400);
    return null;
  }
  if (min !== undefined && min !== null && v.length < min) {
    throw new BizError(message || `${label}长度不能少于 ${min} 字`, 400);
  }
  if (max !== undefined && max !== null && v.length > max) {
    throw new BizError(message || `${label}不能超过 ${max} 字`, 400);
  }
  return v;
}

/** 可选文本：空串归一为 null（对应 Java 版 blankToNull） */
function optional(value, label, max, message) {
  if (isBlank(value)) return null;
  const v = String(value).trim();
  if (max !== undefined && max !== null && v.length > max) {
    throw new BizError(message || `${label}不能超过 ${max} 字`, 400);
  }
  return v;
}

/** 正则校验 */
function pattern(value, regexp, message) {
  if (value === null || value === undefined || value === '') return value;
  if (!regexp.test(String(value))) throw new BizError(message, 400);
  return value;
}

/** 手机号（允许空） */
function phone(value, message) {
  return pattern(value, /^$|^1[3-9]\d{9}$/, message || '手机号格式不正确');
}

/** 邮箱（允许空） */
function email(value, message) {
  if (value === null || value === undefined || value === '') return value;
  const v = String(value).trim();
  if (!/^[^\s@]+@[^\s@]+\.[^\s@]+$/.test(v)) {
    throw new BizError(message || '邮箱格式不正确', 400);
  }
  return v;
}

/** 整数解析（用于查询参数），失败返回默认值 */
function intOf(value, fallback) {
  const n = Number(value);
  return Number.isFinite(n) ? Math.trunc(n) : fallback;
}

/** 布尔解析：'true'/'1' 为真 */
function boolOf(value, fallback) {
  if (value === undefined || value === null || value === '') return fallback;
  const s = String(value).toLowerCase();
  if (s === 'true' || s === '1') return true;
  if (s === 'false' || s === '0') return false;
  return fallback;
}

/** 手机号打码：13800001111 -> 138****11 */
function maskContact(contact) {
  if (isBlank(contact)) return null;
  const s = String(contact);
  if (s.length <= 4) return '****';
  if (s.length <= 7) return s.charAt(0) + '****';
  return s.substring(0, 3) + '****' + s.substring(s.length - 2);
}

/** 校验失败时的第一条提示（与 Java 版字段校验语义一致） */
function fail(message) {
  throw new BizError(message, 400);
}

/** 下划线转小驼峰：lost_post_id -> lostPostId（对齐 MyBatis-Plus 的字段映射与 JSON 输出） */
function toCamel(key) {
  return String(key).replace(/_([a-z0-9])/g, (m, c) => c.toUpperCase());
}

/** 把一行下划线命名记录整体转为小驼峰对象（实体类序列化后的形状） */
function camelize(row) {
  if (!row || typeof row !== 'object') return row;
  const out = {};
  for (const k of Object.keys(row)) out[toCamel(k)] = row[k];
  return out;
}

function camelizeAll(rows) {
  return (rows || []).map(camelize);
}

module.exports = {
  BizError,
  R,
  pageResult,
  normalizePaging,
  paginate,
  isBlank,
  required,
  str,
  optional,
  pattern,
  phone,
  email,
  intOf,
  boolOf,
  maskContact,
  fail,
  toCamel,
  camelize,
  camelizeAll
};
