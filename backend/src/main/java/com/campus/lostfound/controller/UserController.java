package com.campus.lostfound.controller;

import com.campus.lostfound.auth.UserContext;
import com.campus.lostfound.common.R;
import com.campus.lostfound.dto.ChangePasswordDTO;
import com.campus.lostfound.dto.UserUpdateDTO;
import com.campus.lostfound.entity.SysUser;
import com.campus.lostfound.service.UserService;
import jakarta.validation.Valid;
import lombok.RequiredArgsConstructor;
import org.springframework.web.bind.annotation.*;

/**
 * 个人中心：个人资料维护
 */
@RestController
@RequestMapping("/api/user")
@RequiredArgsConstructor
public class UserController {

    private final UserService userService;

    @GetMapping("/profile")
    public R<SysUser> profile() {
        return R.ok(userService.getById(UserContext.userId()));
    }

    @PutMapping("/profile")
    public R<SysUser> updateProfile(@Valid @RequestBody UserUpdateDTO dto) {
        return R.ok("资料已更新", userService.updateProfile(UserContext.userId(), dto));
    }

    @PutMapping("/password")
    public R<Void> changePassword(@Valid @RequestBody ChangePasswordDTO dto) {
        userService.changePassword(UserContext.userId(), dto);
        return R.ok("密码修改成功，请使用新密码重新登录", null);
    }
}
