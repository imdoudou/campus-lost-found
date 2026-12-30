'use strict';

/**
 * 用户模块：注册、登录、个人资料维护与后台用户管理
 * 对应 Java 版 UserService。
 */

const { BizError, pageResult, normalizePaging, paginate } = require('../util');

const ROLE_USER = 'USER';
const ROLE_ADMIN = 'ADMIN';

/** 后台重置密码后的默认密码 */
const DEFAULT_RESET_PASSWORD = '123456';

module.exports = function createUserService(deps) {
  const { store, auth, util } = deps;

  /** 对外安全视图：绝不返回密码哈希 */
  function safe(user) {
    if (!user) return null;
    const { password, ...rest } = user;
    return rest;
  }

  function getById(id) {
    const user = store.findById('sys_user', id);
    if (!user) throw BizError.notFound('用户不存在');
    return user;
  }

  /** 注册：检查用户名重复并校验两次密码一致 */
  function register(dto) {
    const username = util.required(dto.username, '用户名不能为空');
    const password = util.required(dto.password, '密码不能为空');
    const confirmPassword = util.required(dto.confirmPassword, '确认密码不能为空');
    const realName = util.required(dto.realName, '真实姓名不能为空');

    if (username.length < 4 || username.length > 20) {
      throw new BizError('用户名长度需为 4-20 位', 400);
    }
    if (!/^[a-zA-Z0-9_]+$/.test(username)) {
      throw new BizError('用户名只能包含字母、数字和下划线', 400);
    }
    if (password.length < 6 || password.length > 32) {
      throw new BizError('密码长度需为 6-32 位', 400);
    }
    if (password !== confirmPassword) {
      throw new BizError('两次输入的密码不一致', 400);
    }
    util.phone(dto.phone);
    util.email(dto.email);

    if (store.findOne('sys_user', (u) => u.username === username)) {
      throw new BizError('用户名已存在，请更换后重试', 400);
    }

    store.insert('sys_user', {
      username,
      // 密码使用 BCrypt 哈希存储，不保存明文
      password: auth.hashPassword(password),
      real_name: realName,
      phone: dto.phone && String(dto.phone).trim() !== '' ? String(dto.phone).trim() : null,
      email: dto.email && String(dto.email).trim() !== '' ? String(dto.email).trim() : null,
      role: ROLE_USER,
      status: 1
    });
  }

  /** 登录：校验账号状态与密码哈希 */
  function login(dto) {
    const username = util.required(dto.username, '用户名不能为空');
    const password = util.required(dto.password, '密码不能为空');

    const user = store.findOne('sys_user', (u) => u.username === username);
    if (!user || !auth.verifyPassword(password, user.password)) {
      // 统一提示，避免暴露用户名是否存在
      throw new BizError('用户名或密码错误', 400);
    }
    if (user.status === null || user.status === undefined || Number(user.status) === 0) {
      throw new BizError('账号已被禁用，请联系管理员', 400);
    }
    return {
      token: auth.signToken(user),
      expire: auth.EXPIRE_MS,
      user: safe(user)
    };
  }

  /** 维护个人资料（不允许自行修改角色与账号状态） */
  function updateProfile(userId, dto) {
    const user = getById(userId);
    const realName = util.required(dto.realName, '真实姓名不能为空');
    util.phone(dto.phone);
    util.email(dto.email);
    store.update('sys_user', user.id, {
      real_name: realName,
      phone: util.optional(dto.phone, '联系方式', 100),
      email: util.optional(dto.email, '邮箱', 100)
    });
    return safe(getById(userId));
  }

  /** 修改密码：必须校验原密码 */
  function changePassword(userId, dto) {
    const oldPassword = util.required(dto.oldPassword, '原密码不能为空');
    const newPassword = util.required(dto.newPassword, '新密码不能为空');
    const confirmPassword = util.required(dto.confirmPassword, '确认密码不能为空');
    if (newPassword.length < 6 || newPassword.length > 32) {
      throw new BizError('新密码长度需为 6-32 位', 400);
    }
    if (newPassword !== confirmPassword) {
      throw new BizError('两次输入的新密码不一致', 400);
    }
    const user = getById(userId);
    if (!auth.verifyPassword(oldPassword, user.password)) {
      throw new BizError('原密码不正确', 400);
    }
    if (auth.verifyPassword(newPassword, user.password)) {
      throw new BizError('新密码不能与原密码相同', 400);
    }
    store.update('sys_user', user.id, { password: auth.hashPassword(newPassword) });
  }

  /** 后台：分页查询用户 */
  function adminPage(query) {
    const { page, size } = normalizePaging(query.page, query.size);
    let rows = store.all('sys_user').slice();

    if (query.role !== undefined && query.role !== null && String(query.role).trim() !== '') {
      rows = rows.filter((u) => u.role === query.role);
    }
    if (query.status !== undefined && query.status !== null && String(query.status) !== '') {
      const st = Number(query.status);
      rows = rows.filter((u) => Number(u.status) === st);
    }
    const kw = query.keyword ? String(query.keyword).trim() : '';
    if (kw !== '') {
      rows = rows.filter((u) =>
        String(u.username || '').includes(kw)
        || String(u.real_name || '').includes(kw)
        || String(u.phone || '').includes(kw));
    }

    rows.sort(store.descBy('create_time'));
    const total = rows.length;
    return pageResult(paginate(rows, page, size).map(safe), total, page, size);
  }

  /** 后台：启用或禁用账号 */
  function updateStatus(userId, status, operatorId) {
    const user = getById(userId);
    if (Number(user.id) === Number(operatorId)) {
      throw new BizError('不能修改自己的账号状态', 400);
    }
    if (user.role === ROLE_ADMIN && Number(status) === 0) {
      throw new BizError('不能禁用管理员账号', 400);
    }
    store.update('sys_user', userId, { status: Number(status) });
  }

  /** 后台：修改用户角色 */
  function updateRole(userId, role, operatorId) {
    if (role !== ROLE_USER && role !== ROLE_ADMIN) {
      throw new BizError('角色取值不合法', 400);
    }
    if (Number(userId) === Number(operatorId)) {
      throw new BizError('不能修改自己的角色', 400);
    }
    getById(userId);
    store.update('sys_user', userId, { role });
  }

  /** 后台：重置密码为默认密码 */
  function resetPassword(userId) {
    getById(userId);
    store.update('sys_user', userId, { password: auth.hashPassword(DEFAULT_RESET_PASSWORD) });
  }

  function countAll() {
    return store.count('sys_user');
  }

  return {
    safe,
    getById,
    register,
    login,
    updateProfile,
    changePassword,
    adminPage,
    updateStatus,
    updateRole,
    resetPassword,
    countAll,
    DEFAULT_RESET_PASSWORD
  };
};
