'use strict';

/**
 * 寻物线索模块
 * 对应 Java 版 ClueService。
 * 失物记录用于接收线索，招领记录用于接收认领申请，两者业务处理方式不同。
 */

const { BizError } = require('../util');

const TYPE_LOST = 'LOST';
const POST_APPROVED = 'APPROVED';
const NOTIFY_SYSTEM = 'SYSTEM';
const HIDDEN_TEXT = '****（线索内容仅发布者、管理员与线索提供者可见）';

module.exports = function createClueService(deps) {
  const { store, util, notification } = deps;

  function toVo(clue) {
    const post = store.findById('item_post', clue.post_id);
    const u = store.findById('sys_user', clue.user_id);
    return {
      id: clue.id,
      postId: clue.post_id,
      postTitle: post ? post.title : null,
      userId: clue.user_id,
      userName: u ? (u.real_name || u.username) : null,
      content: clue.content,
      contact: clue.contact,
      createTime: clue.create_time
    };
  }

  /** 提交线索（仅针对失物记录） */
  function create(dto, user) {
    if (dto.postId === null || dto.postId === undefined || String(dto.postId).trim() === '') {
      throw new BizError('请选择失物记录', 400);
    }
    const content = util.required(dto.content, '请填写线索内容');
    if (content.length < 5 || content.length > 1000) {
      throw new BizError('线索内容需为 5-1000 字', 400);
    }
    util.optional(dto.contact, '联系方式', 100, '联系方式不能超过 100 字');

    const post = store.findById('item_post', dto.postId);
    if (!post) throw BizError.notFound('失物信息不存在或已被删除');
    if (post.post_type !== TYPE_LOST) {
      throw new BizError('只有失物信息可以补充寻物线索，招领信息请走认领申请', 400);
    }
    if (post.status !== POST_APPROVED) {
      throw new BizError('该信息尚未通过审核或已失效，无法提供线索', 400);
    }
    if (Number(post.user_id) === Number(user.userId)) {
      throw new BizError('不能给自己发布的信息补充线索', 400);
    }

    const clue = store.insert('clue_record', {
      post_id: Number(post.id),
      user_id: Number(user.userId),
      content,
      contact: util.optional(dto.contact, '联系方式', 100)
    });

    notification.send(post.user_id, NOTIFY_SYSTEM, '收到一条新的寻物线索',
      '您发布的失物信息「' + post.title + '」收到一条新线索，请登录查看。', post.id);
    return clue.id;
  }

  /**
   * 查询某条失物记录的线索。
   * 线索内容仅对发布者、管理员与线索提供者本人可见，其它用户只能看到提交条数。
   */
  function listByPost(postId, currentUser) {
    const post = store.findById('item_post', postId);
    if (!post) throw BizError.notFound('信息不存在或已被删除');

    const userId = currentUser ? Number(currentUser.userId) : null;
    const admin = !!(currentUser && currentUser.isAdmin);
    const owner = userId !== null && Number(post.user_id) === userId;

    const clues = store.find('clue_record', (c) => Number(c.post_id) === Number(postId))
      .sort((a, b) => String(b.create_time || '').localeCompare(String(a.create_time || '')))
      .map(toVo);

    if (!owner && !admin) {
      for (const clue of clues) {
        if (userId === null || Number(clue.userId) !== userId) {
          clue.content = HIDDEN_TEXT;
          clue.contact = null;
        }
      }
    }
    return clues;
  }

  /** 查询当前用户提交过的线索 */
  function myClues(user) {
    return store.find('clue_record', (c) => Number(c.user_id) === Number(user.userId))
      .sort((a, b) => String(b.create_time || '').localeCompare(String(a.create_time || '')))
      .map(toVo);
  }

  /** 查询线索数量（列表页展示用） */
  function countByPost(postId) {
    return store.count('clue_record', (c) => Number(c.post_id) === Number(postId));
  }

  /** 删除线索：仅管理员可删除违规线索 */
  function remove(id) {
    store.remove('clue_record', id);
  }

  return { create, listByPost, myClues, countByPost, remove, toVo };
};
