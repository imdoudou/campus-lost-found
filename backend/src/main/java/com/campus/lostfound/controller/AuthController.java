package com.campus.lostfound.controller;

import com.campus.lostfound.auth.PublicAccess;
import com.campus.lostfound.auth.UserContext;
import com.campus.lostfound.common.R;
import com.campus.lostfound.dto.LoginDTO;
import com.campus.lostfound.dto.LoginVO;
import com.campus.lostfound.dto.RegisterDTO;
import com.campus.lostfound.entity.SysUser;
import com.campus.lostfound.service.UserService;
import jakarta.validation.Valid;
import lombok.RequiredArgsConstructor;
import org.springframework.web.bind.annotation.*;

/**
 * 用户认证接口：注册、登录、获取当前登录用户
 */
@RestController
@RequestMapping("/api/auth")
@RequiredArgsConstructor
public class AuthController {

    private final UserService userService;

    @PublicAccess
    @PostMapping("/register")
    public R<Void> register(@Valid @RequestBody RegisterDTO dto) {
        userService.register(dto);
        return R.ok("注册成功，请登录", null);
    }

    @PublicAccess
    @PostMapping("/login")
    public R<LoginVO> login(@Valid @RequestBody LoginDTO dto) {
        return R.ok("登录成功", userService.login(dto));
    }

    /** 获取当前登录用户信息 */
    @GetMapping("/me")
    public R<SysUser> me() {
        return R.ok(userService.getById(UserContext.userId()));
    }

    /**
     * 退出登录：令牌由前端清除，服务端不维护会话状态
     */
    @PostMapping("/logout")
    public R<Void> logout() {
        return R.ok("已退出登录", null);
    }
}
