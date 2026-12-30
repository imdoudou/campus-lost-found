package com.campus.lostfound.service;

import com.baomidou.mybatisplus.core.conditions.query.LambdaQueryWrapper;
import com.campus.lostfound.common.Constants;
import com.campus.lostfound.entity.Announcement;
import com.campus.lostfound.entity.ClaimApplication;
import com.campus.lostfound.entity.ItemPost;
import com.campus.lostfound.entity.SysUser;
import com.campus.lostfound.mapper.*;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Service;

import java.time.LocalDate;
import java.util.LinkedHashMap;
import java.util.Map;

/**
 * 数据统计模块：根据数据库中的有效记录生成基础统计数据
 */
@Service
@RequiredArgsConstructor
public class StatisticsService {

    private final ItemPostMapper postMapper;
    private final ClaimApplicationMapper claimMapper;
    private final SysUserMapper userMapper;
    private final ItemTagMapper tagMapper;
    private final AnnouncementMapper announcementMapper;
    private final MatchRecordMapper matchRecordMapper;

    /** 概览数字卡片 */
    public Map<String, Object> overview() {
        Map<String, Object> data = new LinkedHashMap<>();
        data.put("totalPosts", postMapper.selectCount(null));
        data.put("lostCount", postMapper.selectCount(new LambdaQueryWrapper<ItemPost>()
                .eq(ItemPost::getPostType, Constants.TYPE_LOST)));
        data.put("foundCount", postMapper.selectCount(new LambdaQueryWrapper<ItemPost>()
                .eq(ItemPost::getPostType, Constants.TYPE_FOUND)));
        data.put("approvedCount", postMapper.countApproved());
        data.put("pendingCount", postMapper.countPending());
        data.put("finishedCount", postMapper.countFinishedReturns());
        data.put("userCount", userMapper.selectCount(new LambdaQueryWrapper<SysUser>()));
        data.put("claimTotal", claimMapper.selectCount(new LambdaQueryWrapper<ClaimApplication>()));
        data.put("claimPending", claimMapper.selectCount(new LambdaQueryWrapper<ClaimApplication>()
                .eq(ClaimApplication::getStatus, Constants.APPLY_PENDING)));
        data.put("tagCount", tagMapper.selectCount(null));
        // 匹配记录数：体现核心匹配算法在平台上实际产出的候选推荐规模
        data.put("matchCount", matchRecordMapper.selectCount(null));
        data.put("announcementCount", announcementMapper.selectCount(new LambdaQueryWrapper<Announcement>()
                .eq(Announcement::getStatus, 1)));
        return data;
    }

    /**
     * 后台待办提醒：待审核信息与待处理认领的数量。
     * <p>
     * 供后台侧边栏做红点提醒与轮询使用，只做计数、不返回明细，开销很小。
     */
    public Map<String, Object> todoCount() {
        Map<String, Object> data = new LinkedHashMap<>();
        long pendingPosts = postMapper.countPending();
        long pendingClaims = claimMapper.selectCount(new LambdaQueryWrapper<ClaimApplication>()
                .eq(ClaimApplication::getStatus, Constants.APPLY_PENDING));
        data.put("pendingPosts", pendingPosts);
        data.put("pendingClaims", pendingClaims);
        data.put("total", pendingPosts + pendingClaims);
        return data;
    }

    /** 图表数据 */
    public Map<String, Object> charts() {
        Map<String, Object> data = new LinkedHashMap<>();
        data.put("byCategory", postMapper.countByCategory());
        data.put("byCategoryAndType", postMapper.countByCategoryAndType());
        data.put("byPlace", postMapper.countByPlace());
        data.put("byTag", postMapper.countByTag());
        data.put("byTypeAndStatus", postMapper.countByTypeAndStatus());
        data.put("claimStatus", claimMapper.countByStatus());
        // 近 30 天发布趋势
        data.put("trend", postMapper.countByDate(LocalDate.now().minusDays(29).atStartOfDay()));
        return data;
    }
}
