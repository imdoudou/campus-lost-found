package com.campus.lostfound.controller;

import com.campus.lostfound.auth.PublicAccess;
import com.campus.lostfound.auth.RequireRole;
import com.campus.lostfound.auth.UserContext;
import com.campus.lostfound.common.Constants;
import com.campus.lostfound.common.PageResult;
import com.campus.lostfound.common.R;
import com.campus.lostfound.entity.Announcement;
import com.campus.lostfound.service.AnnouncementService;
import lombok.RequiredArgsConstructor;
import org.springframework.web.bind.annotation.*;

import java.util.List;

/**
 * 公告接口
 */
@RestController
@RequestMapping("/api/announcement")
@RequiredArgsConstructor
public class AnnouncementController {

    private final AnnouncementService announcementService;

    /** 前台：展示已发布的公告 */
    @PublicAccess
    @GetMapping("/list")
    public R<List<Announcement>> list(@RequestParam(required = false) Integer limit) {
        return R.ok(announcementService.listPublished(limit));
    }

    @PublicAccess
    @GetMapping("/detail/{id}")
    public R<Announcement> detail(@PathVariable Long id) {
        return R.ok(announcementService.detail(id));
    }

    /** 后台：公告分页管理 */
    @RequireRole(Constants.ROLE_ADMIN)
    @GetMapping("/page")
    public R<PageResult<Announcement>> page(@RequestParam(defaultValue = "1") int page,
                                            @RequestParam(defaultValue = "10") int size) {
        return R.ok(announcementService.page(page, size));
    }

    @RequireRole(Constants.ROLE_ADMIN)
    @PostMapping
    public R<Void> save(@RequestBody Announcement announcement) {
        announcementService.save(announcement, UserContext.userId());
        return R.ok("保存成功", null);
    }

    @RequireRole(Constants.ROLE_ADMIN)
    @PutMapping("/{id}/status")
    public R<Void> updateStatus(@PathVariable Long id, @RequestParam Integer status) {
        announcementService.updateStatus(id, status);
        return R.ok("状态已更新", null);
    }

    @RequireRole(Constants.ROLE_ADMIN)
    @DeleteMapping("/{id}")
    public R<Void> delete(@PathVariable Long id) {
        announcementService.delete(id);
        return R.ok("删除成功", null);
    }
}
