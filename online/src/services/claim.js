'use strict';

/**
 * 认领申请与核验模块
 * 对应 Java 版 ClaimService。
 *
 * 业务约束：
 *   - 只有招领（FOUND）记录可以接受认领申请，失物记录只接收线索；
 *   - 只有已通过审核且未归还、未关闭的招领记录才能被申请；
 *   - 同一用户对同一记录只能存在一条未撤销/未驳回的申请；
 *   - 同一招领记录一旦存在待审核或已通过的申请，其它用户不能重复申请；
 *   - 审核与归还确认均在后端校验当前状态，避免跳过审批直接归还。
 */

const {
  BizError, pageResult, normalizePaging, paginate, camelize, camelizeAll
} = require('../util');

const TYPE_FOUND = 'FOUND';
const POST_APPROVED = 'APPROVED';
const POST_CLOSED = 'CLOSED';

const CLAIM_NONE = 'NONE';
const CLAIM_PENDING = 'PENDING';
const CLAIM_CLAIMED = 'CLAIMED';
const CLAIM_FINISHED = 'FINISHED';

const APPLY_PENDING = 'PENDING';
const APPLY_APPROVED = 'APPROVED';
const APPLY_REJECTED = 'REJECTED';
const APPLY_FINISHED = 'FINISHED';
const APPLY_CANCELED = 'CANCELED';

const NOTIFY_CLAIM = 'CLAIM';

/** 未被撤销的申请状态 */
const ACTIVE_STATUS = [APPLY_PENDING, APPLY_APPROVED, APPLY_FINISHED];

function statusText(status) {
  switch (status) {
    case APPLY_PENDING: return '待审核';
    case APPLY_APPROVED: return '已通过';
    case APPLY_REJECTED: return '已拒绝';
    case APPLY_FINISHED: return '已完成';
    case APPLY_CANCELED: return '已撤销';
    default: return status;
  }
}

module.exports = function createClaimService(deps) {
  const { store, util, notification, opLog } = deps;

  function requireClaim(id) {
    const claim = store.findById('claim_application', id);
    if (!claim) throw BizError.notFound('认领申请不存在');
    return claim;
  }

  /** 某条招领记录下所有未被撤销的申请 */
  function activeClaimsRaw(postId) {
    return store.find('claim_application', (c) =>
      Number(c.post_id) === Number(postId) && ACTIVE_STATUS.includes(c.status))
      .sort(store.descBy('create_time'));
  }

  function countActiveClaimByUser(postId, userId) {
    return store.count('claim_application', (c) =>
      Number(c.post_id) === Number(postId)
      && Number(c.applicant_id) === Number(userId)
      && ACTIVE_STATUS.includes(c.status));
  }

  /** 提交认领申请 */
  function apply(dto, user) {
    if (dto.postId === null || dto.postId === undefined || String(dto.postId).trim() === '') {
      throw new BizError('请选择要认领的招领记录', 400);
    }
    const verifyDesc = util.required(dto.verifyDesc, '请填写核验描述');
    if (verifyDesc.length < 10 || verifyDesc.length > 1000) {
      throw new BizError('核验描述需为 10-1000 字，请尽量描述物品的特殊特征', 400);
    }
    util.optional(dto.contact, '联系方式', 100, '联系方式不能超过 100 字');

    const post = store.findById('item_post', dto.postId);
    if (!post) throw BizError.notFound('招领信息不存在或已被删除');
    if (post.post_type !== TYPE_FOUND) {
      throw new BizError('只有招领信息可以提交认领申请，失物信息请通过“提供线索”联系', 400);
    }
    if (post.status !== POST_APPROVED) {
      throw new BizError('该招领信息尚未通过审核或已失效，暂时无法申请认领', 400);
    }
    if (post.status === POST_CLOSED || post.claim_status === CLAIM_FINISHED) {
      throw new BizError('该物品已完成归还，不能再次申请认领', 400);
    }
    if (Number(post.user_id) === Number(user.userId)) {
      throw new BizError('不能认领自己发布的招领记录', 400);
    }
    if (countActiveClaimByUser(post.id, user.userId) > 0) {
      throw new BizError('您已对该记录提交过认领申请，请勿重复提交', 400);
    }
    if (post.claim_status === CLAIM_CLAIMED) {
      throw new BizError('该物品已有认领申请通过审核，正在等待交接', 400);
    }
    if (activeClaimsRaw(post.id).length > 0) {
      throw new BizError('该记录已有待审核的认领申请，请等待处理结果，避免重复认领', 400);
    }

    const claim = store.insert('claim_application', {
      post_id: Number(post.id),
      applicant_id: Number(user.userId),
      verify_desc: verifyDesc,
      contact: util.optional(dto.contact, '联系方式', 100),
      status: APPLY_PENDING,
      audit_opinion: null,
      auditor_id: null,
      audit_time: null
    });

    // 更新招领记录的认领状态，使其在列表中显示为「认领中」
    store.update('item_post', post.id, { claim_status: CLAIM_PENDING });

    notification.send(post.user_id, NOTIFY_CLAIM, '收到新的认领申请',
      '您发布的招领信息「' + post.title + '」收到一条认领申请，请及时核验并处理。', post.id);
    return claim.id;
  }

  /** 审核认领申请：招领发布者或管理员可操作 */
  function audit(dto, user) {
    if (util.isBlank(dto.id)) throw new BizError('缺少申请ID', 400);
    if (util.isBlank(dto.status)) throw new BizError('请选择审核结果', 400);
    util.optional(dto.auditOpinion, '审核意见', 500, '审核意见不能超过 500 字');

    const claim = requireClaim(dto.id);
    const post = store.findById('item_post', claim.post_id);
    if (!post) throw BizError.notFound('关联的招领信息不存在');

    if (!user.isAdmin && Number(post.user_id) !== Number(user.userId)) {
      throw BizError.forbidden('只有招领信息发布者或管理员可以审核认领申请');
    }

    const target = dto.status;
    if (![APPLY_APPROVED, APPLY_REJECTED, APPLY_FINISHED].includes(target)) {
      throw new BizError('审核结果不合法', 400);
    }

    // 状态流转校验：避免重复审批或跳过审批直接归还
    if (claim.status === APPLY_PENDING) {
      if (![APPLY_APPROVED, APPLY_REJECTED].includes(target)) {
        throw new BizError('待审核的申请只能设置为通过或拒绝', 400);
      }
    } else if (claim.status === APPLY_APPROVED) {
      if (target !== APPLY_FINISHED) {
        throw new BizError('已通过审核的申请只能执行“确认归还完成”操作', 400);
      }
    } else {
      throw new BizError('该申请当前状态为「' + statusText(claim.status) + '」，不能再次处理', 400);
    }

    store.update('claim_application', claim.id, {
      status: target,
      audit_opinion: dto.auditOpinion === undefined ? null : dto.auditOpinion,
      auditor_id: Number(user.userId),
      audit_time: store.now()
    });

    // 同步招领记录的认领状态，使已完成归还的记录退出有效匹配范围
    if (target === APPLY_APPROVED) {
      store.update('item_post', post.id, { claim_status: CLAIM_CLAIMED });
      notification.send(claim.applicant_id, NOTIFY_CLAIM, '认领申请已通过',
        '您对招领记录「' + post.title + '」的认领申请已通过审核，请尽快完成物品交接。', post.id);
      opLog.record('CLAIM_APPROVE', 'CLAIM', claim.id, '通过认领申请（记录 ' + post.id + '）', user);
    } else if (target === APPLY_REJECTED) {
      store.update('item_post', post.id, { claim_status: CLAIM_NONE });
      notification.send(claim.applicant_id, NOTIFY_CLAIM, '认领申请未通过',
        '您对招领记录「' + post.title + '」的认领申请未通过审核。原因：'
          + (util.isBlank(dto.auditOpinion) ? '核验信息不足' : dto.auditOpinion), post.id);
      opLog.record('CLAIM_REJECT', 'CLAIM', claim.id, '驳回认领申请（记录 ' + post.id + '）', user);
    } else {
      store.update('item_post', post.id, {
        claim_status: CLAIM_FINISHED,
        status: POST_CLOSED,
        update_time: store.now()
      });
      notification.send(claim.applicant_id, NOTIFY_CLAIM, '物品已归还确认',
        '招领记录「' + post.title + '」已确认完成交接归还。', post.id);
      notification.send(post.user_id, NOTIFY_CLAIM, '物品已归还确认',
        '您发布的招领记录「' + post.title + '」已确认完成交接，该记录已退出有效匹配范围。', post.id);
      opLog.record('CLAIM_FINISH', 'CLAIM', claim.id, '确认归还完成（记录 ' + post.id + '）', user);
    }
  }

  /** 申请人撤销自己的申请 */
  function cancel(id, user) {
    const claim = requireClaim(id);
    if (Number(claim.applicant_id) !== Number(user.userId)) {
      throw BizError.forbidden('只能撤销本人提交的申请');
    }
    if (claim.status !== APPLY_PENDING) {
      throw new BizError('只有待审核的申请可以撤销', 400);
    }
    store.update('claim_application', id, {
      status: APPLY_CANCELED,
      audit_opinion: '申请人主动撤销',
      audit_time: store.now()
    });

    // 若该记录已没有其它有效申请，则恢复为可申请状态
    const hasOtherActive = activeClaimsRaw(claim.post_id).some((c) => Number(c.id) !== Number(id));
    if (!hasOtherActive) {
      store.update('item_post', claim.post_id, { claim_status: CLAIM_NONE });
    }
    notification.send(claim.applicant_id, NOTIFY_CLAIM, '认领申请已撤销',
      '您已撤销对招领记录的认领申请。', claim.post_id);
  }

  /** 认领申请视图：补充招领记录与用户信息 */
  function toVo(claim) {
    const post = store.findById('item_post', claim.post_id);
    const applicant = store.findById('sys_user', claim.applicant_id);
    const auditor = claim.auditor_id ? store.findById('sys_user', claim.auditor_id) : null;
    return {
      id: claim.id,
      postId: claim.post_id,
      postTitle: post ? post.title : null,
      postType: post ? post.post_type : null,
      postPublisherId: post ? post.user_id : null,
      applicantId: claim.applicant_id,
      applicantName: applicant ? applicant.real_name : null,
      verifyDesc: claim.verify_desc,
      contact: claim.contact,
      status: claim.status,
      auditOpinion: claim.audit_opinion,
      auditorId: claim.auditor_id,
      auditorName: auditor ? auditor.real_name : null,
      createTime: claim.create_time,
      auditTime: claim.audit_time
    };
  }

  /**
   * 分页查询认领申请。
   * 普通用户只能查询与自己相关的申请（本人提交的，或本人发布的招领记录收到的）。
   */
  function page(query, user) {
    const admin = user.isAdmin;
    const userId = Number(user.userId);

    let applicantId = util.isBlank(query.applicantId) ? null : Number(query.applicantId);
    const publisherId = util.isBlank(query.publisherId) ? null : Number(query.publisherId);

    if (!admin) {
      if (applicantId !== null && applicantId !== userId && publisherId === null) {
        throw BizError.forbidden('无权查看他人的认领申请');
      }
      if (applicantId === null && publisherId === null) {
        applicantId = userId;
      } else if (applicantId !== null && applicantId === userId
        && publisherId !== null && publisherId !== userId) {
        throw BizError.forbidden('无权查看他人的认领申请');
      }
    }

    const { page: p, size } = normalizePaging(query.page, query.size);
    let rows = store.all('claim_application').slice();
    if (!util.isBlank(query.status)) rows = rows.filter((c) => c.status === query.status);
    if (applicantId !== null) rows = rows.filter((c) => Number(c.applicant_id) === applicantId);
    if (publisherId !== null) {
      rows = rows.filter((c) => {
        const post = store.findById('item_post', c.post_id);
        return post && Number(post.user_id) === publisherId;
      });
    }
    if (!util.isBlank(query.postId)) {
      rows = rows.filter((c) => Number(c.post_id) === Number(query.postId));
    }
    if (!util.isBlank(query.keyword)) {
      const kw = String(query.keyword).trim().toLowerCase();
      rows = rows.filter((c) => {
        const post = store.findById('item_post', c.post_id);
        return post && String(post.title || '').toLowerCase().includes(kw);
      });
    }
    rows.sort(store.descBy('create_time'));

    const total = rows.length;
    const vos = paginate(rows, p, size).map(toVo);

    // 核验描述属于私密信息：仅申请人本人、招领发布者与管理员可见
    for (const vo of vos) {
      const canSee = admin
        || Number(vo.applicantId) === userId
        || (vo.postPublisherId !== null && Number(vo.postPublisherId) === userId);
      if (!canSee) {
        vo.verifyDesc = '****（核验信息仅申请人、发布者与管理员可见）';
        vo.contact = null;
      }
    }
    return pageResult(vos, total, p, size);
  }

  /** 查询某条招领记录收到的有效申请（供发布者核验使用） */
  function activeClaims(postId, user) {
    const post = store.findById('item_post', postId);
    if (!post) throw BizError.notFound('招领信息不存在');
    if (!user.isAdmin && Number(post.user_id) !== Number(user.userId)) {
      throw BizError.forbidden('只有招领信息发布者或管理员可以查看认领申请');
    }
    return camelizeAll(activeClaimsRaw(postId));
  }

  return {
    apply,
    audit,
    cancel,
    page,
    activeClaims,
    activeClaimsRaw,
    countActiveClaimByUser,
    requireClaim,
    toVo,
    statusText
  };
};
