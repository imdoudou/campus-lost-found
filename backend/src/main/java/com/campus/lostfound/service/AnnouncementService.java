package com.campus.lostfound.service;

import com.baomidou.mybatisplus.core.conditions.query.LambdaQueryWrapper;
import com.baomidou.mybatisplus.extension.plugins.pagination.Page;
import com.campus.lostfound.common.BusinessException;
import com.campus.lostfound.entity.Announcement;
import com.campus.lostfound.mapper.AnnouncementMapper;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.util.List;

/**
 * 公告模块
 */
@Service
@RequiredArgsConstructor
public class AnnouncementService {

    private final AnnouncementMapper announcementMapper;

    /** 前台：查询已发布的公告 */
    public List<Announcement> listPublished(Integer limit) {
        LambdaQueryWrapper<Announcement> wrapper = new LambdaQueryWrapper<Announcement>()
                .eq(Announcement::getStatus, 1)
                .orderByDesc(Announcement::getCreateTime);
        if (limit != null && limit > 0) {
            wrapper.last("LIMIT " + Math.min(limit, 50));
        }
        return announcementMapper.selectList(wrapper);
    }

    public Announcement detail(Long id) {
        Announcement announcement = announcementMapper.selectById(id);
        if (announcement == null) {
            throw BusinessException.notFound("公告不存在");
        }
        return announcement;
    }

    public com.campus.lostfound.common.PageResult<Announcement> page(int page, int size) {
        return com.campus.lostfound.common.PageResult.of(announcementMapper.selectPage(
                new Page<>(page, size),
                new LambdaQueryWrapper<Announcement>().orderByDesc(Announcement::getCreateTime)));
    }

    @Transactional(rollbackFor = Exception.class)
    public void save(Announcement announcement, Long adminId) {
        if (announcement.getTitle() == null || announcement.getTitle().isBlank()) {
            throw new BusinessException("公告标题不能为空");
        }
        announcement.setTitle(announcement.getTitle().trim());

        // 配图与跳转链接：空字符串统一存为 NULL，链接必须是 http/https，防止 javascript: 之类的伪协议
        announcement.setImageUrl(normalizeText(announcement.getImageUrl(), "配图路径"));
        String link = normalizeText(announcement.getLinkUrl(), "跳转链接");
        if (link != null && !link.startsWith("http://") && !link.startsWith("https://")) {
            throw new BusinessException("跳转链接需以 http:// 或 https:// 开头");
        }
        announcement.setLinkUrl(link);

        if (announcement.getStatus() == null) {
            announcement.setStatus(1);
        }
        if (announcement.getId() == null) {
            announcement.setAdminId(adminId);
            announcementMapper.insert(announcement);
        } else {
            // 用 UpdateWrapper 显式 set，保证「清空配图」能被真正写入
            detail(announcement.getId());
            announcementMapper.update(null, new com.baomidou.mybatisplus.core.conditions.update.LambdaUpdateWrapper<Announcement>()
                    .eq(Announcement::getId, announcement.getId())
                    .set(Announcement::getTitle, announcement.getTitle())
                    .set(Announcement::getContent, announcement.getContent())
                    .set(Announcement::getImageUrl, announcement.getImageUrl())
                    .set(Announcement::getLinkUrl, announcement.getLinkUrl())
                    .set(Announcement::getStatus, announcement.getStatus()));
        }
    }

    /** 去空白：空串按 NULL 处理，并校验长度 */
    private String normalizeText(String value, String field) {
        if (value == null) {
            return null;
        }
        String trimmed = value.trim();
        if (trimmed.isEmpty()) {
            return null;
        }
        if (trimmed.length() > 255) {
            throw new BusinessException(field + "长度不能超过 255 个字符");
        }
        return trimmed;
    }

    @Transactional(rollbackFor = Exception.class)
    public void updateStatus(Long id, Integer status) {
        detail(id);
        Announcement update = new Announcement();
        update.setId(id);
        update.setStatus(status);
        announcementMapper.updateById(update);
    }

    @Transactional(rollbackFor = Exception.class)
    public void delete(Long id) {
        announcementMapper.deleteById(id);
    }
}
