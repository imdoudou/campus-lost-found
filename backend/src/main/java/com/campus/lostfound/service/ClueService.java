package com.campus.lostfound.service;

import com.campus.lostfound.auth.UserContext;
import com.campus.lostfound.common.BusinessException;
import com.campus.lostfound.common.Constants;
import com.campus.lostfound.dto.ClueCreateDTO;
import com.campus.lostfound.dto.ClueVO;
import com.campus.lostfound.entity.ClueRecord;
import com.campus.lostfound.entity.ItemPost;
import com.campus.lostfound.mapper.ClueRecordMapper;
import com.campus.lostfound.mapper.ItemPostMapper;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.util.List;

/**
 * 寻物线索模块：失物记录用于接收线索，招领记录用于接收认领申请，两者业务处理方式不同
 */
@Service
@RequiredArgsConstructor
public class ClueService {

    private final ClueRecordMapper clueMapper;
    private final ItemPostMapper postMapper;
    private final NotificationService notificationService;

    /** 提交线索（仅针对失物记录） */
    @Transactional(rollbackFor = Exception.class)
    public Long create(ClueCreateDTO dto) {
        Long userId = UserContext.userId();
        ItemPost post = postMapper.selectById(dto.getPostId());
        if (post == null) {
            throw BusinessException.notFound("失物信息不存在或已被删除");
        }
        if (!Constants.TYPE_LOST.equals(post.getPostType())) {
            throw new BusinessException("只有失物信息可以补充寻物线索，招领信息请走认领申请");
        }
        if (!Constants.POST_APPROVED.equals(post.getStatus())) {
            throw new BusinessException("该信息尚未通过审核或已失效，无法提供线索");
        }
        if (post.getUserId().equals(userId)) {
            throw new BusinessException("不能给自己发布的信息补充线索");
        }

        ClueRecord clue = new ClueRecord();
        clue.setPostId(dto.getPostId());
        clue.setUserId(userId);
        clue.setContent(dto.getContent().trim());
        clue.setContact(dto.getContact() == null || dto.getContact().isBlank() ? null : dto.getContact().trim());
        clueMapper.insert(clue);

        notificationService.send(post.getUserId(), Constants.NOTIFY_SYSTEM, "收到一条新的寻物线索",
                "您发布的失物信息「" + post.getTitle() + "」收到一条新线索，请登录查看。", post.getId());
        return clue.getId();
    }

    /**
     * 查询某条失物记录的线索。
     * 线索内容仅对发布者、管理员与线索提供者本人可见，其它用户只能看到提交条数。
     */
    public List<ClueVO> listByPost(Long postId) {
        ItemPost post = postMapper.selectById(postId);
        if (post == null) {
            throw BusinessException.notFound("信息不存在或已被删除");
        }
        Long userId = UserContext.get() == null ? null : UserContext.get().getUserId();
        boolean admin = UserContext.isAdmin();
        boolean owner = userId != null && userId.equals(post.getUserId());

        List<ClueVO> clues = clueMapper.selectByPostId(postId);
        if (!owner && !admin) {
            boolean hasOwn = clues.stream().anyMatch(c -> userId != null && userId.equals(c.getUserId()));
            for (ClueVO clue : clues) {
                if (userId == null || !userId.equals(clue.getUserId())) {
                    clue.setContent("****（线索内容仅发布者、管理员与线索提供者可见）");
                    clue.setContact(null);
                }
            }
            if (!hasOwn) {
                return clues;
            }
        }
        return clues;
    }

    /** 查询当前用户提交过的线索 */
    public List<ClueVO> myClues() {
        return clueMapper.selectByUserId(UserContext.userId());
    }

    /** 查询线索数量（列表页展示用） */
    public long countByPost(Long postId) {
        return clueMapper.selectCount(new com.baomidou.mybatisplus.core.conditions.query.LambdaQueryWrapper<ClueRecord>()
                .eq(ClueRecord::getPostId, postId));
    }

    /** 删除线索：仅管理员可删除违规线索 */
    @Transactional(rollbackFor = Exception.class)
    public void delete(Long id) {
        clueMapper.deleteById(id);
    }
}
