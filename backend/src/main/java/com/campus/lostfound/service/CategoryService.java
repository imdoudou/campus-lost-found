package com.campus.lostfound.service;

import com.baomidou.mybatisplus.core.conditions.query.LambdaQueryWrapper;
import com.campus.lostfound.common.BusinessException;
import com.campus.lostfound.entity.ItemCategory;
import com.campus.lostfound.entity.ItemPost;
import com.campus.lostfound.mapper.ItemCategoryMapper;
import com.campus.lostfound.mapper.ItemPostMapper;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.util.List;

/**
 * 分类管理模块
 */
@Service
@RequiredArgsConstructor
public class CategoryService {

    private final ItemCategoryMapper categoryMapper;
    private final ItemPostMapper postMapper;

    /** 查询分类列表，onlyEnabled 为 true 时只返回启用的分类 */
    public List<ItemCategory> list(boolean onlyEnabled) {
        return categoryMapper.selectList(new LambdaQueryWrapper<ItemCategory>()
                .eq(onlyEnabled, ItemCategory::getStatus, 1)
                .orderByAsc(ItemCategory::getSort)
                .orderByAsc(ItemCategory::getId));
    }

    @Transactional(rollbackFor = Exception.class)
    public void save(ItemCategory category) {
        long exists = categoryMapper.selectCount(new LambdaQueryWrapper<ItemCategory>()
                .eq(ItemCategory::getName, category.getName().trim())
                .ne(category.getId() != null, ItemCategory::getId, category.getId()));
        if (exists > 0) {
            throw new BusinessException("该分类名称已存在");
        }
        category.setName(category.getName().trim());
        if (category.getSort() == null) {
            category.setSort(0);
        }
        if (category.getStatus() == null) {
            category.setStatus(1);
        }
        if (category.getId() == null) {
            categoryMapper.insert(category);
        } else {
            categoryMapper.updateById(category);
        }
    }

    /** 删除分类前先检查是否仍被物品记录引用 */
    @Transactional(rollbackFor = Exception.class)
    public void delete(Long id) {
        long used = postMapper.selectCount(new LambdaQueryWrapper<ItemPost>().eq(ItemPost::getCategoryId, id));
        if (used > 0) {
            throw new BusinessException("该分类下仍有 " + used + " 条物品记录，无法删除，可改为停用");
        }
        categoryMapper.deleteById(id);
    }
}
