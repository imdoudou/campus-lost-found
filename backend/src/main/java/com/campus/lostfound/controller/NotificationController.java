package com.campus.lostfound.controller;

import com.campus.lostfound.auth.UserContext;
import com.campus.lostfound.common.PageResult;
import com.campus.lostfound.common.R;
import com.campus.lostfound.entity.Notification;
import com.campus.lostfound.service.NotificationService;
import lombok.RequiredArgsConstructor;
import org.springframework.web.bind.annotation.*;

/**
 * 站内通知接口（个人中心）
 */
@RestController
@RequestMapping("/api/notification")
@RequiredArgsConstructor
public class NotificationController {

    private final NotificationService notificationService;

    @GetMapping("/list")
    public R<PageResult<Notification>> list(@RequestParam(defaultValue = "1") int page,
                                            @RequestParam(defaultValue = "10") int size,
                                            @RequestParam(required = false) Integer isRead) {
        return R.ok(notificationService.page(UserContext.userId(), page, size, isRead));
    }

    @GetMapping("/unread-count")
    public R<Long> unreadCount() {
        return R.ok(notificationService.countUnread(UserContext.userId()));
    }

    @PutMapping("/{id}/read")
    public R<Void> markRead(@PathVariable Long id) {
        notificationService.markRead(id, UserContext.userId());
        return R.ok("已标记为已读", null);
    }

    @PutMapping("/read-all")
    public R<Void> markAllRead() {
        notificationService.markAllRead(UserContext.userId());
        return R.ok("全部标记为已读", null);
    }

    @DeleteMapping("/{id}")
    public R<Void> delete(@PathVariable Long id) {
        notificationService.delete(id, UserContext.userId());
        return R.ok("删除成功", null);
    }
}
