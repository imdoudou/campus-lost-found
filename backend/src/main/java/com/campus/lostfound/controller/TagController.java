package com.campus.lostfound.controller;

import com.campus.lostfound.auth.PublicAccess;
import com.campus.lostfound.auth.RequireRole;
import com.campus.lostfound.common.Constants;
import com.campus.lostfound.common.R;
import com.campus.lostfound.dto.TagVO;
import com.campus.lostfound.service.TagService;
import jakarta.validation.Valid;
import lombok.RequiredArgsConstructor;
import org.springframework.web.bind.annotation.*;

import java.util.List;

/**
 * 物品标签接口（标签是本项目的核心匹配依据）
 */
@RestController
@RequestMapping("/api/tag")
@RequiredArgsConstructor
public class TagController {

    private final TagService tagService;

    /** 查询标签库，可按分组过滤（COLOR / BRAND / SCENE / FEATURE） */
    @PublicAccess
    @GetMapping("/list")
    public R<List<TagVO>> list(@RequestParam(defaultValue = "true") boolean onlyEnabled,
                               @RequestParam(required = false) String group) {
        return R.ok(tagService.toVoList(tagService.list(onlyEnabled, group)));
    }

    @RequireRole(Constants.ROLE_ADMIN)
    @PostMapping
    public R<Void> save(@Valid @RequestBody com.campus.lostfound.entity.ItemTag tag) {
        tagService.save(tag);
        return R.ok("保存成功", null);
    }

    /**
     * 发布信息时用户自填标签（登录即可调用）。
     * 标签库不存在该名称时自动建档并启用，已存在则复用。
     */
    @PostMapping("/custom")
    public R<TagVO> custom(@RequestBody java.util.Map<String, String> body) {
        return R.ok(tagService.createCustom(body.get("name"), body.get("tagGroup")));
    }

    @RequireRole(Constants.ROLE_ADMIN)
    @DeleteMapping("/{id}")
    public R<Void> delete(@PathVariable Long id) {
        tagService.delete(id);
        return R.ok("删除成功", null);
    }
}
