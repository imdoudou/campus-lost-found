'use strict';

/**
 * 基础数据模块：物品分类、物品标签、公告
 * 对应 Java 版 CategoryService / TagService / AnnouncementService。
 *
 * 标签是本项目的核心匹配依据，平台统一维护标签库，
 * 避免用户自由填写导致标签写法不一致而影响匹配效果。
 */

const { BizError, pageResult, normalizePaging, paginate, camelize, camelizeAll } = require('../util');

const TAG_GROUPS = ['COLOR', 'BRAND', 'SCENE', 'FEATURE'];

module.exports = function createBaseService(deps) {
  const { store } = deps;

  // ------------------------------ 分类 ------------------------------

  function categoryList(onlyEnabled) {
    let rows = store.all('item_category').slice();
    if (onlyEnabled) rows = rows.filter((c) => Number(c.status) === 1);
    rows.sort((a, b) => (Number(a.sort) || 0) - (Number(b.sort) || 0));
    return camelizeAll(rows);
  }

  function categorySave(dto) {
    const name = dto.name === null || dto.name === undefined ? '' : String(dto.name).trim();
    if (name === '') throw new BizError('分类名称不能为空', 400);
    const id = dto.id === null || dto.id === undefined || String(dto.id).trim() === ''
      ? null : Number(dto.id);
    const dup = store.findOne('item_category', (c) => c.name === name && c.id !== id);
    if (dup) throw new BizError('该分类名称已存在', 400);

    if (id === null) {
      store.insert('item_category', {
        name,
        sort: dto.sort === null || dto.sort === undefined ? 0 : Number(dto.sort),
        status: dto.status === null || dto.status === undefined ? 1 : Number(dto.status)
      });
    } else {
      if (!store.findById('item_category', id)) throw BizError.notFound('分类不存在');
      store.update('item_category', id, {
        name,
        sort: dto.sort === null || dto.sort === undefined ? 0 : Number(dto.sort),
        status: dto.status === null || dto.status === undefined ? 1 : Number(dto.status)
      });
    }
  }

  function categoryDelete(id) {
    const used = store.count('item_post', (p) => Number(p.category_id) === Number(id));
    if (used > 0) {
      throw new BizError('该分类下仍有 ' + used + ' 条物品记录，无法删除，可改为停用', 400);
    }
    store.remove('item_category', id);
  }

  // ------------------------------ 标签 ------------------------------

  function tagList(onlyEnabled, group) {
    let rows = store.all('item_tag').slice();
    if (onlyEnabled) rows = rows.filter((t) => Number(t.status) === 1);
    if (group !== null && group !== undefined && String(group).trim() !== '') {
      rows = rows.filter((t) => t.tag_group === group);
    }
    rows.sort((a, b) =>
      String(a.tag_group || '').localeCompare(String(b.tag_group || ''))
      || (Number(a.sort) || 0) - (Number(b.sort) || 0));
    return rows.map((t) => ({ id: t.id, name: t.name, tagGroup: t.tag_group }));
  }

  /** 按标签 ID 集合查询可用标签（用于发布信息时校验标签合法性） */
  function tagsByIds(ids) {
    if (!ids || ids.length === 0) return [];
    const set = new Set((ids || []).map(Number));
    return store.find('item_tag', (t) => set.has(Number(t.id)) && Number(t.status) === 1);
  }

  function tagSave(dto) {
    const name = dto.name === null || dto.name === undefined ? '' : String(dto.name).trim();
    if (name === '') throw new BizError('标签名称不能为空', 400);
    const id = dto.id === null || dto.id === undefined || String(dto.id).trim() === ''
      ? null : Number(dto.id);
    const dup = store.findOne('item_tag', (t) => t.name === name && t.id !== id);
    if (dup) throw new BizError('该标签名称已存在', 400);

    let tagGroup = dto.tagGroup;
    if (tagGroup === null || tagGroup === undefined || String(tagGroup).trim() === '') {
      tagGroup = 'FEATURE';
    }
    if (!TAG_GROUPS.includes(tagGroup)) {
      throw new BizError('标签分组只能是 COLOR / BRAND / SCENE / FEATURE', 400);
    }
    const patch = {
      name,
      tag_group: tagGroup,
      sort: dto.sort === null || dto.sort === undefined ? 0 : Number(dto.sort),
      status: dto.status === null || dto.status === undefined ? 1 : Number(dto.status)
    };
    if (id === null) {
      store.insert('item_tag', patch);
    } else {
      if (!store.findById('item_tag', id)) throw BizError.notFound('标签不存在');
      store.update('item_tag', id, patch);
    }
  }

  /** 删除标签时同步解除与物品记录的关联 */
  function tagDelete(id) {
    store.removeWhere('item_tag_rel', (r) => Number(r.tag_id) === Number(id));
    store.remove('item_tag', id);
  }

  /**
   * 用户自填标签：标签库不存在则新建并启用，已存在则复用。
   * 与 Java 版 TagService.createCustom 行为一致：
   * 同名标签被停用时拒绝复用，避免绕过管理员的停用策略。
   */
  function tagCreateCustom(dto) {
    const source = dto || {};
    const name = source.name === null || source.name === undefined
      ? '' : String(source.name).trim().replace(/\s+/g, ' ');
    if (name === '') throw new BizError('标签名称不能为空', 400);
    if (name.length > 20) throw new BizError('标签名称不能超过 20 个字', 400);

    let group = source.tagGroup === null || source.tagGroup === undefined
      ? '' : String(source.tagGroup).trim().toUpperCase();
    if (group === '') group = 'FEATURE';
    if (!TAG_GROUPS.includes(group)) throw new BizError('标签分组不合法', 400);

    const exists = store.findOne('item_tag', (t) => t.name === name);
    if (exists) {
      if (Number(exists.status) !== 1) {
        throw new BizError('标签「' + name + '」已被停用，请换一个名称', 400);
      }
      return { id: exists.id, name: exists.name, tagGroup: exists.tag_group };
    }

    const row = store.insert('item_tag', {
      name,
      tag_group: group,
      sort: 0,
      status: 1
    });
    return { id: row.id, name: row.name, tagGroup: row.tag_group };
  }

  function tagCount() {
    return store.count('item_tag');
  }

  // ------------------------------ 公告 ------------------------------

  function announcementList(limit) {
    let rows = store.find('announcement', (a) => Number(a.status) === 1)
      .sort(store.descBy('create_time'));
    if (limit !== null && limit !== undefined && String(limit).trim() !== '') {
      const n = Number(limit);
      if (Number.isFinite(n) && n > 0) rows = rows.slice(0, n);
    }
    return camelizeAll(rows);
  }

  function announcementDetail(id) {
    const row = store.findById('announcement', id);
    if (!row) throw BizError.notFound('公告不存在');
    return camelize(row);
  }

  function announcementPage(query) {
    const { page, size } = normalizePaging(query.page, query.size);
    const rows = store.all('announcement').slice().sort(store.descBy('create_time'));
    const total = rows.length;
    return pageResult(camelizeAll(paginate(rows, page, size)), total, page, size);
  }

  function announcementSave(dto, user) {
    const source = dto || {};
    const title = source.title === null || source.title === undefined ? '' : String(source.title).trim();
    if (title === '') throw new BizError('公告标题不能为空', 400);
    const status = source.status === null || source.status === undefined ? 1 : Number(source.status);
    const id = source.id === null || source.id === undefined || String(source.id).trim() === ''
      ? null : Number(source.id);

    // 配图与跳转链接：空串统一存 null，链接只允许 http/https，避免 javascript: 之类的伪协议
    const imageUrl = cleanText(source.imageUrl, '配图路径');
    const linkUrl = cleanText(source.linkUrl, '跳转链接');
    if (linkUrl !== null && !/^https?:\/\//i.test(linkUrl)) {
      throw new BizError('跳转链接需以 http:// 或 https:// 开头', 400);
    }

    if (id === null) {
      store.insert('announcement', {
        title,
        content: source.content === undefined ? null : source.content,
        image_url: imageUrl,
        link_url: linkUrl,
        admin_id: user ? user.userId : null,
        status,
        update_time: store.now()
      });
    } else {
      if (!store.findById('announcement', id)) throw BizError.notFound('公告不存在');
      store.update('announcement', id, {
        title,
        content: source.content === undefined ? null : source.content,
        image_url: imageUrl,
        link_url: linkUrl,
        status,
        update_time: store.now()
      });
    }
  }

  /** 去空白并校验长度：空串按 null 处理 */
  function cleanText(value, field) {
    if (value === null || value === undefined) return null;
    const trimmed = String(value).trim();
    if (trimmed === '') return null;
    if (trimmed.length > 255) throw new BizError(field + '长度不能超过 255 个字符', 400);
    return trimmed;
  }

  function announcementUpdateStatus(id, status) {
    announcementDetail(id);
    store.update('announcement', id, { status: Number(status), update_time: store.now() });
  }

  function announcementDelete(id) {
    store.remove('announcement', id);
  }

  function announcementPublishedCount() {
    return store.count('announcement', (a) => Number(a.status) === 1);
  }

  return {
    categoryList, categorySave, categoryDelete,
    tagList, tagsByIds, tagSave, tagDelete, tagCount, tagCreateCustom, TAG_GROUPS,
    announcementList, announcementDetail, announcementPage,
    announcementSave, announcementUpdateStatus, announcementDelete,
    announcementPublishedCount
  };
};
