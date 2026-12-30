package com.campus.lostfound.dto;

import com.campus.lostfound.entity.SysUser;
import lombok.AllArgsConstructor;
import lombok.Data;
import lombok.NoArgsConstructor;

/**
 * 登录成功返回信息
 */
@Data
@NoArgsConstructor
@AllArgsConstructor
public class LoginVO {

    /** 访问令牌 */
    private String token;

    /** 有效期（毫秒） */
    private Long expire;

    /** 用户信息（密码字段已被忽略） */
    private SysUser user;
}
