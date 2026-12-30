package com.campus.lostfound.auth;

import com.campus.lostfound.common.BusinessException;

/**
 * 当前登录用户上下文（基于 ThreadLocal，请求结束后必须清除）
 */
public final class UserContext {

    private static final ThreadLocal<LoginUser> HOLDER = new ThreadLocal<>();

    private UserContext() {
    }

    public static void set(LoginUser user) {
        HOLDER.set(user);
    }

    /** 获取当前登录用户，可能为 null（公开接口未携带令牌时） */
    public static LoginUser get() {
        return HOLDER.get();
    }

    /** 获取当前登录用户，未登录则抛出 401 */
    public static LoginUser require() {
        LoginUser user = HOLDER.get();
        if (user == null) {
            throw BusinessException.unauthorized("请先登录");
        }
        return user;
    }

    public static Long userId() {
        return require().getUserId();
    }

    public static boolean isAdmin() {
        LoginUser user = HOLDER.get();
        return user != null && user.isAdmin();
    }

    public static void clear() {
        HOLDER.remove();
    }
}
