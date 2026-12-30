'use strict';

/**
 * 操作日志模块：为关键管理操作保留记录
 * 对应 Java 版 OperationLogService。日志记录失败不应影响主业务。
 */

const { pageResult, normalizePaging, paginate, camelizeAll } = require('../util');

module.exports = function createOperationLogService(deps) {
  const { store } = deps;

  /** 记录一次操作 */
  function record(action, targetType, targetId, detail, user, req) {
    try {
      store.insert('operation_log', {
        operator_id: user ? user.userId : null,
        operator_name: user ? user.username : null,
        action,
        target_type: targetType,
        target_id: targetId === undefined ? null : targetId,
        detail,
        ip: clientIp(req)
      });
    } catch (e) {
      // 日志记录失败不应影响主业务
    }
  }

  /** 取客户端 IP，优先 X-Forwarded-For（线上经反向代理，真实 IP 在转发头中） */
  function clientIp(req) {
    try {
      if (!req) return null;
      const forwarded = req.headers['x-forwarded-for'];
      if (forwarded && String(forwarded).trim() !== '') {
        return String(forwarded).split(',')[0].trim();
      }
      return (req.socket && req.socket.remoteAddress) || req.ip || null;
    } catch (e) {
      return null;
    }
  }

  function page(query) {
    const { page: p, size } = normalizePaging(query.page, query.size);
    let rows = store.all('operation_log').slice();
    if (query.action !== undefined && query.action !== null && String(query.action).trim() !== '') {
      rows = rows.filter((r) => r.action === query.action);
    }
    if (query.operatorId !== undefined && query.operatorId !== null && String(query.operatorId) !== '') {
      const oid = Number(query.operatorId);
      rows = rows.filter((r) => Number(r.operator_id) === oid);
    }
    rows.sort(store.descBy('create_time'));
    const total = rows.length;
    return pageResult(camelizeAll(paginate(rows, p, size)), total, p, size);
  }

  return { record, page, clientIp };
};
