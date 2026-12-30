'use strict';

/**
 * 站内通知模块
 * 对应 Java 版 NotificationService。通知属于辅助功能，发送失败不影响主业务。
 */

const { pageResult, normalizePaging, paginate, camelize, camelizeAll } = require('../util');

module.exports = function createNotificationService(deps) {
  const { store } = deps;

  /** 发送通知（内部调用，不因通知失败影响主业务） */
  function send(userId, type, title, content, bizId) {
    if (userId === null || userId === undefined) return;
    try {
      store.insert('notification', {
        user_id: Number(userId),
        type,
        title,
        content,
        biz_id: bizId === undefined ? null : bizId,
        is_read: 0
      });
    } catch (e) {
      // 通知属于辅助功能，失败不影响核心业务流程
      console.warn('[notification] 发送失败：' + e.message);
    }
  }

  function page(userId, query) {
    const { page: p, size } = normalizePaging(query.page, query.size);
    let rows = store.find('notification', (r) => Number(r.user_id) === Number(userId));
    if (query.isRead !== undefined && query.isRead !== null && String(query.isRead) !== '') {
      const v = Number(query.isRead);
      rows = rows.filter((r) => Number(r.is_read) === v);
    }
    rows.sort(store.descBy('create_time'));
    const total = rows.length;
    return pageResult(camelizeAll(paginate(rows, p, size)), total, p, size);
  }

  function countUnread(userId) {
    return store.count('notification',
      (r) => Number(r.user_id) === Number(userId) && Number(r.is_read) === 0);
  }

  function markRead(id, userId) {
    const row = store.findOne('notification',
      (r) => Number(r.id) === Number(id) && Number(r.user_id) === Number(userId));
    if (row) store.update('notification', row.id, { is_read: 1 });
  }

  function markAllRead(userId) {
    const rows = store.find('notification',
      (r) => Number(r.user_id) === Number(userId) && Number(r.is_read) === 0);
    for (const r of rows) store.update('notification', r.id, { is_read: 1 });
  }

  function remove(id, userId) {
    store.removeWhere('notification',
      (r) => Number(r.id) === Number(id) && Number(r.user_id) === Number(userId));
  }

  function get(id) {
    return camelize(store.findById('notification', id));
  }

  return { send, page, countUnread, markRead, markAllRead, remove, get };
};
