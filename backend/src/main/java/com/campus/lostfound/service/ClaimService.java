package com.campus.lostfound.service;

import com.baomidou.mybatisplus.core.conditions.query.LambdaQueryWrapper;
import com.baomidou.mybatisplus.core.conditions.update.LambdaUpdateWrapper;
import com.baomidou.mybatisplus.core.metadata.IPage;
import com.baomidou.mybatisplus.extension.plugins.pagination.Page;
import com.campus.lostfound.auth.UserContext;
import com.campus.lostfound.common.BusinessException;
import com.campus.lostfound.common.Constants;
import com.campus.lostfound.common.PageResult;
import com.campus.lostfound.dto.ClaimAuditDTO;
import com.campus.lostfound.dto.ClaimCreateDTO;
import com.campus.lostfound.dto.ClaimQueryDTO;
import com.campus.lostfound.dto.ClaimVO;
import com.campus.lostfound.entity.ClaimApplication;
import com.campus.lostfound.entity.ItemPost;
import com.campus.lostfound.mapper.ClaimApplicationMapper;
import com.campus.lostfound.mapper.ItemPostMapper;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.time.LocalDateTime;
import java.util.List;

/**
 * 认领申请与核验模块
 * <p>
 * 业务约束：
 * <ul>
 *     <li>只有招领（FOUND）记录可以接受认领申请，失物记录只接收线索；</li>
 *     <li>只有已通过审核且未归还、未关闭的招领记录才能被申请；</li>
 *     <li>同一用户对同一记录只能存在一条未撤销/未驳回的申请；</li>
 *     <li>同一招领记录一旦存在待审核或已通过的申请，其它用户不能重复申请；</li>
 *     <li>审核与归还确认均在后端校验当前状态，并使用事务保证状态流转的一致性。</li>
 * </ul>
 */
@Service
@RequiredArgsConstructor
public class ClaimService {

    private final ClaimApplicationMapper claimMapper;
    private final ItemPostMapper postMapper;
    private final NotificationService notificationService;
    private final OperationLogService operationLogService;

    /** 提交认领申请 */
    @Transactional(rollbackFor = Exception.class)
    public Long apply(ClaimCreateDTO dto) {
        Long userId = UserContext.userId();
        ItemPost post = postMapper.selectById(dto.getPostId());
        if (post == null) {
            throw BusinessException.notFound("招领信息不存在或已被删除");
        }
        if (!Constants.TYPE_FOUND.equals(post.getPostType())) {
            throw new BusinessException("只有招领信息可以提交认领申请，失物信息请通过“提供线索”联系");
        }
        if (!Constants.POST_APPROVED.equals(post.getStatus())) {
            throw new BusinessException("该招领信息尚未通过审核或已失效，暂时无法申请认领");
        }
        if (Constants.POST_CLOSED.equals(post.getStatus())
                || Constants.CLAIM_FINISHED.equals(post.getClaimStatus())) {
            throw new BusinessException("该物品已完成归还，不能再次申请认领");
        }
        if (post.getUserId().equals(userId)) {
            throw new BusinessException("不能认领自己发布的招领记录");
        }
        if (claimMapper.countActiveClaimByUser(dto.getPostId(), userId) > 0) {
            throw new BusinessException("您已对该记录提交过认领申请，请勿重复提交");
        }
        if (Constants.CLAIM_CLAIMED.equals(post.getClaimStatus())) {
            throw new BusinessException("该物品已有认领申请通过审核，正在等待交接");
        }
        List<ClaimApplication> activeClaims = claimMapper.selectActiveClaims(dto.getPostId());
        if (!activeClaims.isEmpty()) {
            throw new BusinessException("该记录已有待审核的认领申请，请等待处理结果，避免重复认领");
        }

        ClaimApplication claim = new ClaimApplication();
        claim.setPostId(dto.getPostId());
        claim.setApplicantId(userId);
        claim.setVerifyDesc(dto.getVerifyDesc().trim());
        claim.setContact(dto.getContact() == null || dto.getContact().isBlank() ? null : dto.getContact().trim());
        claim.setStatus(Constants.APPLY_PENDING);
        claimMapper.insert(claim);

        // 更新招领记录的认领状态，使其在列表中显示为“认领中”
        postMapper.update(null, new LambdaUpdateWrapper<ItemPost>()
                .eq(ItemPost::getId, post.getId())
                .set(ItemPost::getClaimStatus, Constants.CLAIM_PENDING));

        notificationService.send(post.getUserId(), Constants.NOTIFY_CLAIM, "收到新的认领申请",
                "您发布的招领信息「" + post.getTitle() + "」收到一条认领申请，请及时核验并处理。", post.getId());
        return claim.getId();
    }

    /** 审核认领申请：招领发布者或管理员可操作 */
    @Transactional(rollbackFor = Exception.class)
    public void audit(ClaimAuditDTO dto) {
        ClaimApplication claim = requireClaim(dto.getId());
        ItemPost post = postMapper.selectById(claim.getPostId());
        if (post == null) {
            throw BusinessException.notFound("关联的招领信息不存在");
        }
        Long userId = UserContext.userId();
        boolean admin = UserContext.isAdmin();
        if (!admin && !post.getUserId().equals(userId)) {
            throw BusinessException.forbidden("只有招领信息发布者或管理员可以审核认领申请");
        }

        String target = dto.getStatus();
        if (!List.of(Constants.APPLY_APPROVED, Constants.APPLY_REJECTED, Constants.APPLY_FINISHED)
                .contains(target)) {
            throw new BusinessException("审核结果不合法");
        }

        // 状态流转校验：避免重复审批或跳过审批直接归还
        if (Constants.APPLY_PENDING.equals(claim.getStatus())) {
            if (!List.of(Constants.APPLY_APPROVED, Constants.APPLY_REJECTED).contains(target)) {
                throw new BusinessException("待审核的申请只能设置为通过或拒绝");
            }
        } else if (Constants.APPLY_APPROVED.equals(claim.getStatus())) {
            if (!Constants.APPLY_FINISHED.equals(target)) {
                throw new BusinessException("已通过审核的申请只能执行“确认归还完成”操作");
            }
        } else {
            throw new BusinessException("该申请当前状态为「" + statusText(claim.getStatus()) + "」，不能再次处理");
        }

        claimMapper.update(null, new LambdaUpdateWrapper<ClaimApplication>()
                .eq(ClaimApplication::getId, claim.getId())
                .set(ClaimApplication::getStatus, target)
                .set(ClaimApplication::getAuditOpinion, dto.getAuditOpinion())
                .set(ClaimApplication::getAuditorId, userId)
                .set(ClaimApplication::getAuditTime, LocalDateTime.now()));

        // 同步招领记录的认领状态，使已完成归还的记录退出有效匹配范围
        if (Constants.APPLY_APPROVED.equals(target)) {
            postMapper.update(null, new LambdaUpdateWrapper<ItemPost>()
                    .eq(ItemPost::getId, post.getId())
                    .set(ItemPost::getClaimStatus, Constants.CLAIM_CLAIMED));
            notificationService.send(claim.getApplicantId(), Constants.NOTIFY_CLAIM, "认领申请已通过",
                    "您对招领记录「" + post.getTitle() + "」的认领申请已通过审核，请尽快完成物品交接。", post.getId());
            operationLogService.record("CLAIM_APPROVE", "CLAIM", claim.getId(),
                    "通过认领申请（记录 " + post.getId() + "）");
        } else if (Constants.APPLY_REJECTED.equals(target)) {
            postMapper.update(null, new LambdaUpdateWrapper<ItemPost>()
                    .eq(ItemPost::getId, post.getId())
                    .set(ItemPost::getClaimStatus, Constants.CLAIM_NONE));
            notificationService.send(claim.getApplicantId(), Constants.NOTIFY_CLAIM, "认领申请未通过",
                    "您对招领记录「" + post.getTitle() + "」的认领申请未通过审核。原因：" +
                            (dto.getAuditOpinion() == null ? "核验信息不足" : dto.getAuditOpinion()), post.getId());
            operationLogService.record("CLAIM_REJECT", "CLAIM", claim.getId(),
                    "驳回认领申请（记录 " + post.getId() + "）");
        } else {
            postMapper.update(null, new LambdaUpdateWrapper<ItemPost>()
                    .eq(ItemPost::getId, post.getId())
                    .set(ItemPost::getClaimStatus, Constants.CLAIM_FINISHED)
                    .set(ItemPost::getStatus, Constants.POST_CLOSED));
            notificationService.send(claim.getApplicantId(), Constants.NOTIFY_CLAIM, "物品已归还确认",
                    "招领记录「" + post.getTitle() + "」已确认完成交接归还。", post.getId());
            notificationService.send(post.getUserId(), Constants.NOTIFY_CLAIM, "物品已归还确认",
                    "您发布的招领记录「" + post.getTitle() + "」已确认完成交接，该记录已退出有效匹配范围。", post.getId());
            operationLogService.record("CLAIM_FINISH", "CLAIM", claim.getId(),
                    "确认归还完成（记录 " + post.getId() + "）");
        }
    }

    /** 申请人撤销自己的申请 */
    @Transactional(rollbackFor = Exception.class)
    public void cancel(Long id) {
        ClaimApplication claim = requireClaim(id);
        if (!claim.getApplicantId().equals(UserContext.userId())) {
            throw BusinessException.forbidden("只能撤销本人提交的申请");
        }
        if (!Constants.APPLY_PENDING.equals(claim.getStatus())) {
            throw new BusinessException("只有待审核的申请可以撤销");
        }
        claimMapper.update(null, new LambdaUpdateWrapper<ClaimApplication>()
                .eq(ClaimApplication::getId, id)
                .set(ClaimApplication::getStatus, Constants.APPLY_CANCELED)
                .set(ClaimApplication::getAuditOpinion, "申请人主动撤销")
                .set(ClaimApplication::getAuditTime, LocalDateTime.now()));

        // 若该记录已没有其它有效申请，则恢复为可申请状态
        boolean hasOtherActive = claimMapper.selectActiveClaims(claim.getPostId()).stream()
                .anyMatch(c -> !c.getId().equals(id));
        if (!hasOtherActive) {
            postMapper.update(null, new LambdaUpdateWrapper<ItemPost>()
                    .eq(ItemPost::getId, claim.getPostId())
                    .set(ItemPost::getClaimStatus, Constants.CLAIM_NONE));
        }
        notificationService.send(claim.getApplicantId(), Constants.NOTIFY_CLAIM, "认领申请已撤销",
                "您已撤销对招领记录的认领申请。", claim.getPostId());
    }

    /**
     * 分页查询认领申请。
     * 普通用户只能查询与自己相关的申请（本人提交的，或本人发布的招领记录收到的）。
     */
    public PageResult<ClaimVO> page(ClaimQueryDTO query) {
        Long userId = UserContext.userId();
        boolean admin = UserContext.isAdmin();
        if (!admin) {
            // 普通用户强制限定范围，避免通过接口参数越权查看他人申请
            if (query.getApplicantId() != null && !query.getApplicantId().equals(userId)
                    && query.getPublisherId() == null) {
                throw BusinessException.forbidden("无权查看他人的认领申请");
            }
            if (query.getApplicantId() == null && query.getPublisherId() == null) {
                query.setApplicantId(userId);
            } else if (query.getApplicantId() != null && query.getApplicantId().equals(userId)
                    && query.getPublisherId() != null && !query.getPublisherId().equals(userId)) {
                throw BusinessException.forbidden("无权查看他人的认领申请");
            }
        }
        int page = query.getPage() == null || query.getPage() < 1 ? 1 : query.getPage();
        int size = query.getSize() == null || query.getSize() < 1 ? 10 : Math.min(query.getSize(), 50);
        IPage<ClaimVO> result = claimMapper.selectClaimPage(new Page<>(page, size), query);

        // 核验描述属于私密信息：仅申请人本人、招领发布者与管理员可见
        for (ClaimVO vo : result.getRecords()) {
            boolean canSee = admin || vo.getApplicantId().equals(userId)
                    || (vo.getPostPublisherId() != null && vo.getPostPublisherId().equals(userId));
            if (!canSee) {
                vo.setVerifyDesc("****（核验信息仅申请人、发布者与管理员可见）");
                vo.setContact(null);
            }
        }
        return PageResult.of(result);
    }

    public ClaimApplication requireClaim(Long id) {
        ClaimApplication claim = claimMapper.selectById(id);
        if (claim == null) {
            throw BusinessException.notFound("认领申请不存在");
        }
        return claim;
    }

    /** 查询某条招领记录收到的有效申请（供发布者核验使用） */
    public List<ClaimApplication> activeClaims(Long postId) {
        ItemPost post = postMapper.selectById(postId);
        if (post == null) {
            throw BusinessException.notFound("招领信息不存在");
        }
        Long userId = UserContext.userId();
        if (!UserContext.isAdmin() && !post.getUserId().equals(userId)) {
            throw BusinessException.forbidden("只有招领信息发布者或管理员可以查看认领申请");
        }
        return claimMapper.selectActiveClaims(postId);
    }

    private String statusText(String status) {
        return switch (status) {
            case Constants.APPLY_PENDING -> "待审核";
            case Constants.APPLY_APPROVED -> "已通过";
            case Constants.APPLY_REJECTED -> "已拒绝";
            case Constants.APPLY_FINISHED -> "已完成";
            case Constants.APPLY_CANCELED -> "已撤销";
            default -> status;
        };
    }
}
