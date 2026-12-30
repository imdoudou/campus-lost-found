package com.campus.lostfound.controller;

import com.campus.lostfound.auth.PublicAccess;
import com.campus.lostfound.auth.RequireRole;
import com.campus.lostfound.common.Constants;
import com.campus.lostfound.common.R;
import com.campus.lostfound.entity.ItemCategory;
import com.campus.lostfound.service.CategoryService;
import jakarta.validation.Valid;
import lombok.RequiredArgsConstructor;
import org.springframework.web.bind.annotation.*;

import java.util.List;

/**
 * 物品分类接口
 */
@RestController
@RequestMapping("/api/category")
@RequiredArgsConstructor
public class CategoryController {

    private final CategoryService categoryService;

    /** 查询分类列表（前台只需启用中的分类） */
    @PublicAccess
    @GetMapping("/list")
    public R<List<ItemCategory>> list(@RequestParam(defaultValue = "true") boolean onlyEnabled) {
        return R.ok(categoryService.list(onlyEnabled));
    }

    @RequireRole(Constants.ROLE_ADMIN)
    @PostMapping
    public R<Void> save(@Valid @RequestBody ItemCategory category) {
        categoryService.save(category);
        return R.ok("保存成功", null);
    }

    @RequireRole(Constants.ROLE_ADMIN)
    @DeleteMapping("/{id}")
    public R<Void> delete(@PathVariable Long id) {
        categoryService.delete(id);
        return R.ok("删除成功", null);
    }
}
