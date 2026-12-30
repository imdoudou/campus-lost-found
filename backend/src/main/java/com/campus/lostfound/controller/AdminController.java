package com.campus.lostfound.controller;

import com.campus.lostfound.auth.RequireRole;
import com.campus.lostfound.auth.UserContext;
import com.campus.lostfound.common.Constants;
import com.campus.lostfound.common.PageResult;
import com.campus.lostfound.common.R;
import com.campus.lostfound.entity.OperationLog;
import com.campus.lostfound.entity.SysUser;
import com.campus.lostfound.service.OperationLogService;
import com.campus.lostfound.service.StatisticsService;
import com.campus.lostfound.service.UserService;
import lombok.RequiredArgsConstructor;
import org.springframework.web.bind.annotation.*;

import java.util.Map;

/**
 * 后台管理接口：用户管理、操作日志与数据统计
 * <p>
 * 类级别的 @RequireRole 会在后端拦截器中对角色做统一校验，
 * 不依赖前端隐藏菜单，避免普通用户直接调用管理接口造成越权。
 */
@RequireRole(Constants.ROLE_ADMIN)
@RestController
@RequestMapping("/api/admin")
@RequiredArgsConstructor
public class AdminController {

    private final UserService userService;
    private final OperationLogService operationLogService;
    private final StatisticsService statisticsService;

    // ---------------- 用户管理 ----------------

    @GetMapping("/users")
    public R<PageResult<SysUser>> users(@RequestParam(defaultValue = "1") int page,
                                        @RequestParam(defaultValue = "10") int size,
                                        @RequestParam(required = false) String keyword,
                                        @RequestParam(required = false) String role,
                                        @RequestParam(required = false) Integer status) {
        return R.ok(userService.page(page, size, keyword, role, status));
    }

    /** 启用或禁用账号 */
    @PutMapping("/users/{id}/status")
    public R<Void> updateUserStatus(@PathVariable Long id, @RequestParam Integer status) {
        userService.updateStatus(id, status, UserContext.userId());
        operationLogService.record("USER_STATUS", "SYS_USER", id, "将账号状态修改为 " + (status == 1 ? "正常" : "禁用"));
        return R.ok("账号状态已更新", null);
    }

    /** 修改用户角色 */
    @PutMapping("/users/{id}/role")
    public R<Void> updateUserRole(@PathVariable Long id, @RequestParam String role) {
        userService.updateRole(id, role, UserContext.userId());
        operationLogService.record("USER_ROLE", "SYS_USER", id, "将用户角色修改为 " + role);
        return R.ok("角色已更新", null);
    }

    /** 重置用户密码为默认密码 */
    @PutMapping("/users/{id}/reset-password")
    public R<Void> resetPassword(@PathVariable Long id) {
        userService.resetPassword(id);
        operationLogService.record("USER_RESET_PASSWORD", "SYS_USER", id, "重置用户密码为默认密码");
        return R.ok("密码已重置为 123456", null);
    }

    // ---------------- 操作日志 ----------------

    @GetMapping("/logs")
    public R<PageResult<OperationLog>> logs(@RequestParam(defaultValue = "1") int page,
                                            @RequestParam(defaultValue = "10") int size,
                                            @RequestParam(required = false) String action,
                                            @RequestParam(required = false) Long operatorId) {
        return R.ok(operationLogService.page(page, size, action, operatorId));
    }

    // ---------------- 数据统计 ----------------

    /** 后台待办数量：用于侧边栏红点提醒（待审信息 / 待处理认领） */
    @GetMapping("/todo-count")
    public R<Map<String, Object>> todoCount() {
        return R.ok(statisticsService.todoCount());
    }

    @GetMapping("/statistics/overview")
    public R<Map<String, Object>> overview() {
        return R.ok(statisticsService.overview());
    }

    @GetMapping("/statistics/charts")
    public R<Map<String, Object>> charts() {
        return R.ok(statisticsService.charts());
    }
}
