package com.campus.lostfound.service;

import com.baomidou.mybatisplus.core.conditions.query.LambdaQueryWrapper;
import com.campus.lostfound.common.BusinessException;
import com.campus.lostfound.dto.TagVO;
import com.campus.lostfound.entity.ItemTag;
import com.campus.lostfound.entity.ItemTagRel;
import com.campus.lostfound.mapper.ItemTagMapper;
import com.campus.lostfound.mapper.ItemTagRelMapper;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.util.List;
import java.util.stream.Collectors;

/**
 * 标签管理模块
 * <p>
 * 标签是本项目的核心匹配依据，平台统一维护标签库，
 * 避免用户自由填写导致标签写法不一致而影响匹配效果。
 */
@Service
@RequiredArgsConstructor
public class TagService {

    /** 标签分组的合法取值，与数据库注释保持一致 */
    private static final java.util.Set<String> GROUPS =
            java.util.Set.of("COLOR", "BRAND", "SCENE", "FEATURE");

    private final ItemTagMapper tagMapper;
    private final ItemTagRelMapper tagRelMapper;

    public List<ItemTag> list(boolean onlyEnabled, String group) {
        return tagMapper.selectList(new LambdaQueryWrapper<ItemTag>()
                .eq(onlyEnabled, ItemTag::getStatus, 1)
                .eq(group != null && !group.isBlank(), ItemTag::getTagGroup, group)
                .orderByAsc(ItemTag::getTagGroup)
                .orderByAsc(ItemTag::getSort));
    }

    public List<TagVO> toVoList(List<ItemTag> tags) {
        return tags.stream().map(t -> new TagVO(t.getId(), t.getName(), t.getTagGroup()))
                .collect(Collectors.toList());
    }

    @Transactional(rollbackFor = Exception.class)
    public void save(ItemTag tag) {
        long exists = tagMapper.selectCount(new LambdaQueryWrapper<ItemTag>()
                .eq(ItemTag::getName, tag.getName().trim())
                .ne(tag.getId() != null, ItemTag::getId, tag.getId()));
        if (exists > 0) {
            throw new BusinessException("该标签名称已存在");
        }
        tag.setName(tag.getName().trim());
        if (tag.getSort() == null) {
            tag.setSort(0);
        }
        if (tag.getStatus() == null) {
            tag.setStatus(1);
        }
        if (tag.getTagGroup() == null || tag.getTagGroup().isBlank()) {
            tag.setTagGroup("FEATURE");
        }
        if (tag.getId() == null) {
            tagMapper.insert(tag);
        } else {
            tagMapper.updateById(tag);
        }
    }

    /**
     * 用户自填标签（发布信息时使用）。
     * <p>
     * 设计取舍：标签是匹配的核心依据，但真实场景中的品牌、颜色、特征无法穷举，
     * 因此允许用户自行补充。处理规则是「先查后建」：
     * <ul>
     *   <li>标签库中已有同名标签 → 直接复用其 ID，避免同一特征出现多种写法；</li>
     *   <li>不存在 → 以当前分组新建并立即启用，后续其它用户也能选到；</li>
     *   <li>同名标签被管理员停用 → 拒绝复用，避免绕过停用策略。</li>
     * </ul>
     * 并发下同名插入可能撞唯一索引，此时回查一次并复用，保证接口幂等。
     */
    @Transactional(rollbackFor = Exception.class)
    public TagVO createCustom(String rawName, String rawGroup) {
        String name = rawName == null ? "" : rawName.trim().replaceAll("\\s+", " ");
        if (name.isEmpty()) {
            throw new BusinessException("标签名称不能为空");
        }
        if (name.length() > 20) {
            throw new BusinessException("标签名称不能超过 20 个字");
        }
        String group = rawGroup == null || rawGroup.isBlank()
                ? "FEATURE" : rawGroup.trim().toUpperCase();
        if (!GROUPS.contains(group)) {
            throw new BusinessException("标签分组不合法");
        }

        ItemTag exists = findByExactName(name);
        if (exists != null) {
            if (exists.getStatus() == null || exists.getStatus() != 1) {
                throw new BusinessException("标签「" + name + "」已被停用，请换一个名称");
            }
            return new TagVO(exists.getId(), exists.getName(), exists.getTagGroup());
        }

        ItemTag tag = new ItemTag();
        tag.setName(name);
        tag.setTagGroup(group);
        tag.setSort(0);
        tag.setStatus(1);
        try {
            tagMapper.insert(tag);
        } catch (org.springframework.dao.DuplicateKeyException e) {
            ItemTag again = findByExactName(name);
            if (again == null) {
                throw new BusinessException("标签创建失败，请重试");
            }
            return new TagVO(again.getId(), again.getName(), again.getTagGroup());
        }
        return new TagVO(tag.getId(), tag.getName(), tag.getTagGroup());
    }

    private ItemTag findByExactName(String name) {
        return tagMapper.selectOne(new LambdaQueryWrapper<ItemTag>()
                .eq(ItemTag::getName, name)
                .last("LIMIT 1"));
    }

    /** 删除标签时同步解除与物品记录的关联 */
    @Transactional(rollbackFor = Exception.class)
    public void delete(Long id) {
        tagRelMapper.delete(new LambdaQueryWrapper<ItemTagRel>().eq(ItemTagRel::getTagId, id));
        tagMapper.deleteById(id);
    }

    /** 按标签名集合查询标签，用于发布信息时校验标签合法性 */
    public List<ItemTag> listByIds(List<Long> ids) {
        if (ids == null || ids.isEmpty()) {
            return List.of();
        }
        return tagMapper.selectList(new LambdaQueryWrapper<ItemTag>()
                .in(ItemTag::getId, ids)
                .eq(ItemTag::getStatus, 1));
    }

    public long countAll() {
        return tagMapper.selectCount(null);
    }
}
