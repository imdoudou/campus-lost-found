'use strict';

/**
 * 失物信息管理 / 招领信息管理 / 信息搜索与筛选模块
 * 对应 Java 版 PostService。
 */

const {
  BizError, pageResult, normalizePaging, paginate, maskContact
} = require('../util');

const TYPE_LOST = 'LOST';
const TYPE_FOUND = 'FOUND';

const POST_PENDING = 'PENDING';
const POST_APPROVED = 'APPROVED';
const POST_REJECTED = 'REJECTED';
const POST_WITHDRAWN = 'WITHDRAWN';
const POST_CLOSED = 'CLOSED';

const CLAIM_NONE = 'NONE';
const CLAIM_CLAIMED = 'CLAIMED';
const CLAIM_FINISHED = 'FINISHED';

const APPLY_PENDING = 'PENDING';
const APPLY_APPROVED = 'APPROVED';
const APPLY_CANCELED = 'CANCELED';

const NOTIFY_AUDIT = 'AUDIT';
const NOTIFY_SYSTEM = 'SYSTEM';

/** 允许修改的状态 */
const EDITABLE_STATUS = [POST_PENDING, POST_APPROVED, POST_REJECTED];

/** 模糊匹配：模拟 MySQL 默认排序规则的忽略大小写比较 */
function like(haystack, needle) {
  if (haystack === null || haystack === undefined) return false;
  return String(haystack).toLowerCase().includes(String(needle).toLowerCase());
}

module.exports = function createPostService(deps) {
  // match 服务与 post 服务互相依赖（审核通过后要触发生成候选匹配），
  // 因此通过 registry 延迟取用，避免构造顺序上的循环依赖。
  const { store, util, notification, opLog, claim, registry } = deps;
  const matchOf = () => (registry && registry.match) || null;

  // ------------------------------------------------------------------
  // 视图组装
  // ------------------------------------------------------------------

  function categoryName(categoryId) {
    const c = store.findById('item_category', categoryId);
    return c ? c.name : null;
  }

  function tagsOf(postId) {
    const rels = store.find('item_tag_rel', (r) => Number(r.post_id) === Number(postId));
    const out = [];
    for (const rel of rels) {
      const tag = store.findById('item_tag', rel.tag_id);
      if (tag) out.push({ id: tag.id, name: tag.name, tagGroup: tag.tag_group });
    }
    return out;
  }

  function imagesOf(postId) {
    return store.find('item_image', (i) => Number(i.post_id) === Number(postId))
      .sort((a, b) => Number(a.id) - Number(b.id))
      .map((i) => i.path);
  }

  /** 行记录 -> PostVO（字段命名与接口文档一致） */
  function toVo(row) {
    if (!row) return null;
    const publisher = store.findById('sys_user', row.user_id);
    return {
      id: row.id,
      userId: row.user_id,
      categoryId: row.category_id,
      postType: row.post_type,
      title: row.title,
      description: row.description,
      color: row.color,
      brand: row.brand,
      modelNo: row.model_no,
      place: row.place,
      occurTime: row.occur_time,
      contact: row.contact,
      secretFeature: row.secret_feature,
      status: row.status,
      claimStatus: row.claim_status,
      auditOpinion: row.audit_opinion,
      viewCount: row.view_count,
      createTime: row.create_time,
      updateTime: row.update_time,
      categoryName: categoryName(row.category_id),
      publisherName: publisher ? publisher.real_name : null,
      publisherUsername: publisher ? publisher.username : null,
      tags: [],
      images: [],
      ownerView: false,
      myApplied: false
    };
  }

  /** 批量补充标签与图片 */
  function fillExtras(vos) {
    for (const vo of vos) {
      vo.tags = tagsOf(vo.id);
      vo.images = imagesOf(vo.id);
    }
  }

  /** 隐私控制：联系方式与核验特征只对发布者本人和管理员开放 */
  function applyVisibility(vo, user) {
    const admin = !!(user && user.isAdmin);
    const owner = !!(user && Number(user.userId) === Number(vo.userId));
    vo.ownerView = owner || admin;
    if (!vo.ownerView) {
      vo.secretFeature = null;
      vo.contact = maskContact(vo.contact);
      vo.auditOpinion = null;
    }
    return vo;
  }

  // ------------------------------------------------------------------
  // 查询
  // ------------------------------------------------------------------

  /** 信息搜索与筛选 */
  function list(query, user) {
    const { page, size } = normalizePaging(query.page, query.size);
    let rows = store.all('item_post').slice();

    if (!util.isBlank(query.postType)) rows = rows.filter((r) => r.post_type === query.postType);
    if (!util.isBlank(query.categoryId)) {
      rows = rows.filter((r) => Number(r.category_id) === Number(query.categoryId));
    }
    if (!util.isBlank(query.userId)) {
      rows = rows.filter((r) => Number(r.user_id) === Number(query.userId));
    }
    if (!util.isBlank(query.keyword)) {
      const kw = String(query.keyword).trim();
      rows = rows.filter((r) =>
        like(r.title, kw) || like(r.description, kw) || like(r.place, kw)
        || like(r.brand, kw) || like(r.color, kw));
    }
    if (!util.isBlank(query.place)) {
      const p = String(query.place).trim();
      rows = rows.filter((r) => like(r.place, p));
    }
    if (!util.isBlank(query.tagId)) {
      const tagId = Number(query.tagId);
      const postIdsWithTag = new Set(
        store.find('item_tag_rel', (r) => Number(r.tag_id) === tagId).map((r) => Number(r.post_id))
      );
      rows = rows.filter((r) => postIdsWithTag.has(Number(r.id)));
    }
    // 时间区间：统一格式的字符串可直接按字典序比较
    if (!util.isBlank(query.startTime)) {
      const s = String(query.startTime).trim().replace('T', ' ');
      rows = rows.filter((r) => r.occur_time && String(r.occur_time) >= s);
    }
    if (!util.isBlank(query.endTime)) {
      const e = String(query.endTime).trim().replace('T', ' ');
      rows = rows.filter((r) => r.occur_time && String(r.occur_time) <= e);
    }
    if (!util.isBlank(query.status)) {
      rows = rows.filter((r) => r.status === query.status);
    } else if (util.boolOf(query.onlyValid, true)) {
      rows = rows.filter((r) => r.status === POST_APPROVED);
    }

    const orderBy = query.orderBy || 'newest';
    if (orderBy === 'oldest') {
      rows.sort(store.ascBy('create_time'));
    } else if (orderBy === 'occur') {
      rows.sort((a, b) => String(b.occur_time || '').localeCompare(String(a.occur_time || ''))
        || String(b.create_time || '').localeCompare(String(a.create_time || '')));
    } else if (orderBy === 'hot') {
      rows.sort((a, b) => (Number(b.view_count) || 0) - (Number(a.view_count) || 0)
        || String(b.create_time || '').localeCompare(String(a.create_time || '')));
    } else {
      rows.sort(store.descBy('create_time'));
    }

    const total = rows.length;
    const vos = paginate(rows, page, size).map(toVo);
    fillExtras(vos);
    vos.forEach((vo) => applyVisibility(vo, user));
    return pageResult(vos, total, page, size);
  }

  /** 我的发布（含待审核、已驳回、已撤回等全部状态） */
  function myPosts(query, user) {
    return list(Object.assign({}, query, {
      userId: user.userId,
      onlyValid: false
    }), user);
  }

  /** 查看详情 */
  function detail(id, user, increaseView) {
    const row = store.findById('item_post', id);
    if (!row) throw BizError.notFound('物品信息不存在或已被删除');

    const owner = !!(user && Number(user.userId) === Number(row.user_id));
    const admin = !!(user && user.isAdmin);

    // 未通过审核、已驳回或已撤回的信息，只有本人与管理员可以查看
    if (row.status !== POST_APPROVED && !owner && !admin) {
      throw BizError.forbidden('该信息尚未通过审核或已失效，无法查看');
    }

    const vo = toVo(row);
    fillExtras([vo]);
    applyVisibility(vo, user);

    if (increaseView !== false) {
      store.update('item_post', row.id, { view_count: (Number(row.view_count) || 0) + 1 });
      vo.viewCount = (Number(row.view_count) || 0) + 1;
    }
    if (user) {
      vo.myApplied = claim.countActiveClaimByUser(id, user.userId) > 0;
    }
    return vo;
  }

  // ------------------------------------------------------------------
  // 发布与维护
  // ------------------------------------------------------------------

  function validate(dto) {
    if (dto.postType !== TYPE_LOST && dto.postType !== TYPE_FOUND) {
      throw new BizError('信息类型只能是失物（LOST）或招领（FOUND）', 400);
    }
    if (dto.categoryId === null || dto.categoryId === undefined || String(dto.categoryId).trim() === '') {
      throw new BizError('请选择物品分类', 400);
    }
    const category = store.findById('item_category', dto.categoryId);
    if (!category) throw new BizError('所选物品分类不存在', 400);

    util.required(dto.title, '物品名称不能为空');
    util.str(dto.title, '物品名称', 1, 100, '物品名称不能超过 100 字');
    util.required(dto.description, '物品描述不能为空');
    util.str(dto.description, '物品描述', 1, 1000, '物品描述不能超过 1000 字');
    util.required(dto.place, '地点不能为空');
    util.str(dto.place, '地点', 1, 100, '地点不能超过 100 字');
    util.required(dto.occurTime, '请选择丢失或拾获时间');
    util.optional(dto.contact, '联系方式', 100, '联系方式不能超过 100 字');
    util.optional(dto.secretFeature, '核验特征', 500, '核验特征不能超过 500 字');

    if (!dto.tagIds || !Array.isArray(dto.tagIds) || dto.tagIds.length === 0) {
      throw new BizError('请至少选择 1 个物品标签，标签是匹配推荐的核心依据', 400);
    }

    const occur = require('../algorithm').toDate(dto.occurTime);
    if (!occur) throw new BizError('丢失或拾获时间格式不正确', 400);
    if (occur.getTime() > Date.now() + 3600 * 1000) {
      throw new BizError('丢失或拾获时间不能晚于当前时间', 400);
    }
  }

  function saveTags(postId, tagIds) {
    const ids = (tagIds || []).map(Number);
    for (const id of ids) {
      const tag = store.findById('item_tag', id);
      if (tag && Number(tag.status) === 1) {
        store.insert('item_tag_rel', { post_id: postId, tag_id: tag.id });
      }
    }
  }

  function saveImages(postId, paths) {
    for (const p of paths || []) {
      if (p === null || p === undefined || String(p).trim() === '') continue;
      store.insert('item_image', { post_id: postId, path: String(p).trim() });
    }
  }

  /** 时间归一化：接受 2026-10-10 10:00:00 / 2026-10-10T10:00 / 2026-10-10 */
  function normalizeTime(value) {
    const text = String(value).trim().replace('T', ' ');
    if (/^\d{4}-\d{2}-\d{2}$/.test(text)) return text + ' 00:00:00';
    if (/^\d{4}-\d{2}-\d{2} \d{2}:\d{2}$/.test(text)) return text + ':00';
    return text;
  }

  /** 发布或修改失物/招领信息 */
  function save(dto, user) {
    validate(dto);

    const fields = {
      category_id: Number(dto.categoryId),
      post_type: dto.postType,
      title: String(dto.title).trim(),
      description: String(dto.description).trim(),
      color: util.optional(dto.color, '颜色', 50),
      brand: util.optional(dto.brand, '品牌', 50),
      model_no: util.optional(dto.modelNo, '型号', 50),
      place: String(dto.place).trim(),
      occur_time: normalizeTime(dto.occurTime),
      contact: util.optional(dto.contact, '联系方式', 100),
      secret_feature: util.optional(dto.secretFeature, '核验特征', 500)
    };

    if (dto.id === null || dto.id === undefined || String(dto.id).trim() === '') {
      const post = store.insert('item_post', Object.assign({
        user_id: user.userId,
        status: POST_PENDING,
        claim_status: CLAIM_NONE,
        view_count: 0,
        audit_opinion: null,
        update_time: store.now()
      }, fields));
      saveTags(post.id, dto.tagIds);
      saveImages(post.id, dto.images);
      notification.send(user.userId, NOTIFY_SYSTEM, '信息已提交，等待审核',
        '您发布的「' + post.title + '」已提交，管理员审核通过后将进入公开列表并参与候选匹配。',
        post.id);
      return post.id;
    }

    const exist = requirePost(dto.id);
    if (Number(exist.user_id) !== Number(user.userId) && !user.isAdmin) {
      throw BizError.forbidden('只能修改本人发布的信息');
    }
    if (exist.status === POST_CLOSED || exist.claim_status === CLAIM_FINISHED) {
      throw new BizError('该记录已完成归还并归档，不能再修改', 400);
    }
    if (!EDITABLE_STATUS.includes(exist.status)) {
      throw new BizError('当前状态不允许修改', 400);
    }

    store.update('item_post', exist.id, Object.assign({}, fields, {
      // 修改后需要重新审核，避免绕过审核修改关键内容
      status: POST_PENDING,
      audit_opinion: null,
      update_time: store.now()
    }));

    // 标签与图片整体重建，避免残留旧数据
    store.removeWhere('item_tag_rel', (r) => Number(r.post_id) === Number(exist.id));
    store.removeWhere('item_image', (r) => Number(r.post_id) === Number(exist.id));
    saveTags(exist.id, dto.tagIds);
    saveImages(exist.id, dto.images);
    return exist.id;
  }

  /** 撤回本人发布的信息 */
  function withdraw(id, user) {
    const post = requirePost(id);
    if (Number(post.user_id) !== Number(user.userId) && !user.isAdmin) {
      throw BizError.forbidden('只能撤回本人发布的信息');
    }
    if (!EDITABLE_STATUS.includes(post.status)) {
      throw new BizError('当前状态不允许撤回', 400);
    }
    if (post.claim_status === CLAIM_CLAIMED) {
      throw new BizError('该物品的认领申请已通过审核，正在交接中，不能撤回', 400);
    }

    // 撤回时同步撤销仍在待审核的认领申请，避免出现悬空申请
    const activeClaims = claim.activeClaimsRaw(id);
    for (const c of activeClaims) {
      if (c.status === APPLY_PENDING) {
        store.update('claim_application', c.id, {
          status: APPLY_CANCELED,
          audit_opinion: '发布者已撤回该招领信息，申请自动撤销',
          audit_time: store.now()
        });
        notification.send(c.applicant_id, 'CLAIM', '认领申请已自动撤销',
          '您申请的招领记录「' + post.title + '」已被发布者撤回，申请自动撤销。', id);
      } else if (c.status === APPLY_APPROVED) {
        throw new BizError('存在已通过审核的认领申请，无法撤回，请先完成交接或联系管理员', 400);
      }
    }

    store.update('item_post', id, {
      status: POST_WITHDRAWN,
      claim_status: CLAIM_NONE,
      update_time: store.now()
    });
    opLog.record('POST_WITHDRAW', 'ITEM_POST', id, '撤回信息「' + post.title + '」');
  }

  /** 删除信息：仅管理员或本人删除已撤回/已驳回的记录 */
  function remove(id, user) {
    const post = requirePost(id);
    if (!user.isAdmin && Number(post.user_id) !== Number(user.userId)) {
      throw BizError.forbidden('只能删除本人发布的信息');
    }
    if (!user.isAdmin && ![POST_WITHDRAWN, POST_REJECTED].includes(post.status)) {
      throw new BizError('只有已撤回或已驳回的信息可以删除，请先撤回', 400);
    }
    store.removeWhere('item_tag_rel', (r) => Number(r.post_id) === Number(id));
    store.removeWhere('item_image', (r) => Number(r.post_id) === Number(id));
    store.removeWhere('match_record',
      (r) => Number(r.lost_post_id) === Number(id) || Number(r.found_post_id) === Number(id));
    store.remove('item_post', id);
    opLog.record('POST_DELETE', 'ITEM_POST', id, '删除信息「' + post.title + '」');
  }

  /** 后台信息审核 */
  function audit(dto, user) {
    const post = requirePost(dto.id);
    if (post.status !== POST_PENDING) {
      throw new BizError('只有待审核的信息可以执行审核操作', 400);
    }
    if (![POST_APPROVED, POST_REJECTED].includes(dto.status)) {
      throw new BizError('审核结果只能是通过或驳回', 400);
    }

    store.update('item_post', post.id, {
      status: dto.status,
      audit_opinion: dto.auditOpinion === undefined ? null : dto.auditOpinion,
      update_time: store.now()
    });

    const approved = dto.status === POST_APPROVED;
    notification.send(post.user_id, NOTIFY_AUDIT,
      approved ? '信息审核通过' : '信息审核未通过',
      approved
        ? '您发布的「' + post.title + '」已通过审核，现已进入公开列表并参与候选匹配。'
        : '您发布的「' + post.title + '」未通过审核。原因：'
          + (util.isBlank(dto.auditOpinion) ? '未填写审核意见' : dto.auditOpinion),
      post.id);
    opLog.record(approved ? 'AUDIT_PASS' : 'AUDIT_REJECT', 'ITEM_POST', post.id,
      (approved ? '审核通过' : '审核驳回') + '信息「' + post.title + '」');

    // 审核通过后立即生成候选匹配并通知发布者
    if (approved) {
      const m = matchOf();
      if (m) m.refreshMatches(post.id);
    }
  }

  function requirePost(id) {
    if (util.isBlank(id)) throw BizError.notFound('物品信息不存在或已被删除');
    const post = store.findById('item_post', id);
    if (!post) throw BizError.notFound('物品信息不存在或已被删除');
    return post;
  }

  return {
    list,
    myPosts,
    detail,
    save,
    withdraw,
    remove,
    audit,
    requirePost,
    toVo,
    fillExtras,
    applyVisibility,
    tagsOf,
    imagesOf
  };
};
