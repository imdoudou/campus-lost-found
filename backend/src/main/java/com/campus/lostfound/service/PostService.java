package com.campus.lostfound.service;

import com.baomidou.mybatisplus.core.conditions.query.LambdaQueryWrapper;
import com.baomidou.mybatisplus.core.conditions.update.LambdaUpdateWrapper;
import com.baomidou.mybatisplus.core.metadata.IPage;
import com.baomidou.mybatisplus.extension.plugins.pagination.Page;
import com.campus.lostfound.auth.UserContext;
import com.campus.lostfound.common.BusinessException;
import com.campus.lostfound.common.Constants;
import com.campus.lostfound.common.PageResult;
import com.campus.lostfound.dto.*;
import com.campus.lostfound.entity.*;
import com.campus.lostfound.mapper.*;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import java.util.stream.Collectors;

/**
 * 失物信息管理 / 招领信息管理 / 信息搜索与筛选模块
 */
@Slf4j
@Service
@RequiredArgsConstructor
public class PostService {

    private final ItemPostMapper postMapper;
    private final ItemTagRelMapper tagRelMapper;
    private final ItemImageMapper imageMapper;
    private final ClaimApplicationMapper claimMapper;
    private final CategoryService categoryService;
    private final TagService tagService;
    private final NotificationService notificationService;
    private final OperationLogService operationLogService;
    private final MatchService matchService;

    /** 有效状态集合（可公开、可参与匹配） */
    private static final List<String> EDITABLE_STATUS = List.of(
            Constants.POST_PENDING, Constants.POST_APPROVED, Constants.POST_REJECTED);

    // ------------------------------------------------------------------
    // 查询
    // ------------------------------------------------------------------

    /** 分页条件查询（信息搜索与筛选模块） */
    public PageResult<PostVO> page(PostQueryDTO q) {
        int page = q.getPage() == null || q.getPage() < 1 ? 1 : q.getPage();
        int size = q.getSize() == null || q.getSize() < 1 ? 10 : Math.min(q.getSize(), 50);
        q.setPage(page);
        q.setSize(size);

        IPage<PostVO> result = postMapper.selectPostPage(new Page<>(page, size), q);
        fillExtras(result.getRecords());
        Long currentUserId = currentUserId();
        result.getRecords().forEach(vo -> applyVisibility(vo, currentUserId));
        return PageResult.of(result);
    }

    /** 查看详情 */
    public PostVO detail(Long id, boolean increaseView) {
        PostVO vo = postMapper.selectPostDetail(id);
        if (vo == null) {
            throw BusinessException.notFound("物品信息不存在或已被删除");
        }
        Long currentUserId = currentUserId();
        boolean owner = currentUserId != null && currentUserId.equals(vo.getUserId());
        boolean admin = UserContext.isAdmin();

        // 未通过审核、已驳回或已撤回的信息，只有本人与管理员可以查看
        if (!Constants.POST_APPROVED.equals(vo.getStatus()) && !owner && !admin) {
            throw BusinessException.forbidden("该信息尚未通过审核或已失效，无法查看");
        }

        fillExtras(List.of(vo));
        applyVisibility(vo, currentUserId);
        if (increaseView) {
            postMapper.update(null, new LambdaUpdateWrapper<ItemPost>()
                    .eq(ItemPost::getId, id)
                    .setSql("view_count = view_count + 1"));
            vo.setViewCount((vo.getViewCount() == null ? 0 : vo.getViewCount()) + 1);
        }
        if (currentUserId != null) {
            vo.setMyApplied(claimMapper.countActiveClaimByUser(id, currentUserId) > 0);
        }
        return vo;
    }

    // ------------------------------------------------------------------
    // 发布与维护
    // ------------------------------------------------------------------

    /** 发布或修改失物/招领信息 */
    @Transactional(rollbackFor = Exception.class)
    public Long save(PostSaveDTO dto) {
        Long userId = UserContext.userId();
        validate(dto);

        if (dto.getId() == null) {
            ItemPost post = new ItemPost();
            post.setUserId(userId);
            applyEditableFields(post, dto);
            post.setStatus(Constants.POST_PENDING);
            post.setClaimStatus(Constants.CLAIM_NONE);
            post.setViewCount(0);
            postMapper.insert(post);
            saveTags(post.getId(), dto.getTagIds());
            saveImages(post.getId(), dto.getImages());
            notificationService.send(userId, Constants.NOTIFY_SYSTEM, "信息已提交，等待审核",
                    "您发布的「" + post.getTitle() + "」已提交，管理员审核通过后将进入公开列表并参与候选匹配。",
                    post.getId());
            return post.getId();
        }

        ItemPost exist = requirePost(dto.getId());
        boolean admin = UserContext.isAdmin();
        if (!exist.getUserId().equals(userId) && !admin) {
            throw BusinessException.forbidden("只能修改本人发布的信息");
        }
        if (Constants.POST_CLOSED.equals(exist.getStatus())
                || Constants.CLAIM_FINISHED.equals(exist.getClaimStatus())) {
            throw new BusinessException("该记录已完成归还并归档，不能再修改");
        }
        if (!EDITABLE_STATUS.contains(exist.getStatus())) {
            throw new BusinessException("当前状态不允许修改");
        }

        // 使用 UpdateWrapper 显式设置字段，保证清空可选字段时也能生效
        postMapper.update(null, new LambdaUpdateWrapper<ItemPost>()
                .eq(ItemPost::getId, exist.getId())
                .set(ItemPost::getCategoryId, dto.getCategoryId())
                .set(ItemPost::getPostType, dto.getPostType())
                .set(ItemPost::getTitle, dto.getTitle().trim())
                .set(ItemPost::getDescription, dto.getDescription().trim())
                .set(ItemPost::getColor, blankToNull(dto.getColor()))
                .set(ItemPost::getBrand, blankToNull(dto.getBrand()))
                .set(ItemPost::getModelNo, blankToNull(dto.getModelNo()))
                .set(ItemPost::getPlace, dto.getPlace().trim())
                .set(ItemPost::getOccurTime, dto.getOccurTime())
                .set(ItemPost::getContact, blankToNull(dto.getContact()))
                .set(ItemPost::getSecretFeature, blankToNull(dto.getSecretFeature()))
                // 修改后需要重新审核，避免绕过审核修改关键内容
                .set(ItemPost::getStatus, Constants.POST_PENDING)
                .set(ItemPost::getAuditOpinion, null));

        // 标签与图片整体重建，避免残留旧数据
        tagRelMapper.delete(new LambdaQueryWrapper<ItemTagRel>().eq(ItemTagRel::getPostId, exist.getId()));
        imageMapper.delete(new LambdaQueryWrapper<ItemImage>().eq(ItemImage::getPostId, exist.getId()));
        saveTags(exist.getId(), dto.getTagIds());
        saveImages(exist.getId(), dto.getImages());
        return exist.getId();
    }

    /** 撤回本人发布的信息 */
    @Transactional(rollbackFor = Exception.class)
    public void withdraw(Long id) {
        ItemPost post = requirePost(id);
        Long userId = UserContext.userId();
        if (!post.getUserId().equals(userId) && !UserContext.isAdmin()) {
            throw BusinessException.forbidden("只能撤回本人发布的信息");
        }
        if (!List.of(Constants.POST_PENDING, Constants.POST_APPROVED, Constants.POST_REJECTED).contains(post.getStatus())) {
            throw new BusinessException("当前状态不允许撤回");
        }
        if (Constants.CLAIM_CLAIMED.equals(post.getClaimStatus())) {
            throw new BusinessException("该物品的认领申请已通过审核，正在交接中，不能撤回");
        }

        // 撤回时同步撤销仍在待审核的认领申请，避免出现悬空申请
        List<ClaimApplication> activeClaims = claimMapper.selectActiveClaims(id);
        for (ClaimApplication claim : activeClaims) {
            if (Constants.APPLY_PENDING.equals(claim.getStatus())) {
                ClaimApplication cancel = new ClaimApplication();
                cancel.setId(claim.getId());
                cancel.setStatus(Constants.APPLY_CANCELED);
                cancel.setAuditOpinion("发布者已撤回该招领信息，申请自动撤销");
                cancel.setAuditTime(java.time.LocalDateTime.now());
                claimMapper.updateById(cancel);
                notificationService.send(claim.getApplicantId(), Constants.NOTIFY_CLAIM, "认领申请已自动撤销",
                        "您申请的招领记录「" + post.getTitle() + "」已被发布者撤回，申请自动撤销。", id);
            } else if (Constants.APPLY_APPROVED.equals(claim.getStatus())) {
                throw new BusinessException("存在已通过审核的认领申请，无法撤回，请先完成交接或联系管理员");
            }
        }

        postMapper.update(null, new LambdaUpdateWrapper<ItemPost>()
                .eq(ItemPost::getId, id)
                .set(ItemPost::getStatus, Constants.POST_WITHDRAWN)
                .set(ItemPost::getClaimStatus, Constants.CLAIM_NONE));
        operationLogService.record("POST_WITHDRAW", "ITEM_POST", id, "撤回信息「" + post.getTitle() + "」");
    }

    /** 删除信息：仅管理员或本人删除已撤回/已驳回的记录 */
    @Transactional(rollbackFor = Exception.class)
    public void delete(Long id) {
        ItemPost post = requirePost(id);
        boolean admin = UserContext.isAdmin();
        if (!admin && !post.getUserId().equals(UserContext.userId())) {
            throw BusinessException.forbidden("只能删除本人发布的信息");
        }
        if (!admin && !List.of(Constants.POST_WITHDRAWN, Constants.POST_REJECTED).contains(post.getStatus())) {
            throw new BusinessException("只有已撤回或已驳回的信息可以删除，请先撤回");
        }
        tagRelMapper.delete(new LambdaQueryWrapper<ItemTagRel>().eq(ItemTagRel::getPostId, id));
        imageMapper.delete(new LambdaQueryWrapper<ItemImage>().eq(ItemImage::getPostId, id));
        postMapper.deleteById(id);
        operationLogService.record("POST_DELETE", "ITEM_POST", id, "删除信息「" + post.getTitle() + "」");
    }

    /** 后台信息审核 */
    @Transactional(rollbackFor = Exception.class)
    public void audit(AuditDTO dto) {
        ItemPost post = requirePost(dto.getId());
        if (!Constants.POST_PENDING.equals(post.getStatus())) {
            throw new BusinessException("只有待审核的信息可以执行审核操作");
        }
        if (!List.of(Constants.POST_APPROVED, Constants.POST_REJECTED).contains(dto.getStatus())) {
            throw new BusinessException("审核结果只能是通过或驳回");
        }
        postMapper.update(null, new LambdaUpdateWrapper<ItemPost>()
                .eq(ItemPost::getId, dto.getId())
                .set(ItemPost::getStatus, dto.getStatus())
                .set(ItemPost::getAuditOpinion, dto.getAuditOpinion()));

        boolean approved = Constants.POST_APPROVED.equals(dto.getStatus());
        notificationService.send(post.getUserId(), Constants.NOTIFY_AUDIT,
                approved ? "信息审核通过" : "信息审核未通过",
                approved
                        ? "您发布的「" + post.getTitle() + "」已通过审核，现已进入公开列表并参与候选匹配。"
                        : "您发布的「" + post.getTitle() + "」未通过审核。原因：" +
                        (dto.getAuditOpinion() == null ? "未填写审核意见" : dto.getAuditOpinion()),
                post.getId());
        operationLogService.record(approved ? "AUDIT_PASS" : "AUDIT_REJECT", "ITEM_POST",
                post.getId(), (approved ? "审核通过" : "审核驳回") + "信息「" + post.getTitle() + "」");

        // 审核通过后立即生成候选匹配并通知发布者
        if (approved) {
            matchService.refreshMatches(post.getId());
        }
    }

    // ------------------------------------------------------------------
    // 辅助方法
    // ------------------------------------------------------------------

    public ItemPost requirePost(Long id) {
        ItemPost post = postMapper.selectById(id);
        if (post == null) {
            throw BusinessException.notFound("物品信息不存在或已被删除");
        }
        return post;
    }

    /** 批量补充标签与图片，避免循环单条查询 */
    private void fillExtras(List<PostVO> posts) {
        if (posts == null || posts.isEmpty()) {
            return;
        }
        List<Long> ids = posts.stream().map(PostVO::getId).collect(Collectors.toList());

        Map<Long, List<TagVO>> tagMap = tagRelMapper.selectTagsByPostIds(ids).stream()
                .collect(Collectors.groupingBy(PostTagVO::getPostId,
                        Collectors.mapping(r -> new TagVO(r.getTagId(), r.getTagName(), r.getTagGroup()),
                                Collectors.toList())));

        Map<Long, List<String>> imageMap = imageMapper.selectList(new LambdaQueryWrapper<ItemImage>()
                        .in(ItemImage::getPostId, ids)
                        .orderByAsc(ItemImage::getId)).stream()
                .collect(Collectors.groupingBy(ItemImage::getPostId,
                        Collectors.mapping(ItemImage::getPath, Collectors.toList())));

        for (PostVO vo : posts) {
            vo.setTags(tagMap.getOrDefault(vo.getId(), new ArrayList<>()));
            vo.setImages(imageMap.getOrDefault(vo.getId(), new ArrayList<>()));
        }
    }

    /** 隐私控制：联系方式与核验特征只对发布者本人和管理员开放 */
    private void applyVisibility(PostVO vo, Long currentUserId) {
        boolean admin = UserContext.isAdmin();
        boolean owner = currentUserId != null && currentUserId.equals(vo.getUserId());
        vo.setOwnerView(owner || admin);
        if (!vo.getOwnerView()) {
            vo.setSecretFeature(null);
            vo.setContact(maskContact(vo.getContact()));
            vo.setAuditOpinion(null);
        }
    }

    private String maskContact(String contact) {
        if (contact == null || contact.isBlank()) {
            return null;
        }
        if (contact.length() <= 4) {
            return "****";
        }
        if (contact.length() <= 7) {
            return contact.charAt(0) + "****";
        }
        return contact.substring(0, 3) + "****" + contact.substring(contact.length() - 2);
    }

    private void validate(PostSaveDTO dto) {
        if (!List.of(Constants.TYPE_LOST, Constants.TYPE_FOUND).contains(dto.getPostType())) {
            throw new BusinessException("信息类型只能是失物（LOST）或招领（FOUND）");
        }
        boolean categoryExists = categoryService.list(false).stream()
                .anyMatch(c -> c.getId().equals(dto.getCategoryId()));
        if (!categoryExists) {
            throw new BusinessException("所选物品分类不存在");
        }
        if (dto.getTagIds() == null || dto.getTagIds().isEmpty()) {
            throw new BusinessException("请至少选择 1 个物品标签，标签是匹配推荐的核心依据");
        }
        if (dto.getOccurTime() != null && dto.getOccurTime().isAfter(java.time.LocalDateTime.now().plusHours(1))) {
            throw new BusinessException("丢失或拾获时间不能晚于当前时间");
        }
    }

    private void applyEditableFields(ItemPost post, PostSaveDTO dto) {
        post.setCategoryId(dto.getCategoryId());
        post.setPostType(dto.getPostType());
        post.setTitle(dto.getTitle().trim());
        post.setDescription(dto.getDescription().trim());
        post.setColor(blankToNull(dto.getColor()));
        post.setBrand(blankToNull(dto.getBrand()));
        post.setModelNo(blankToNull(dto.getModelNo()));
        post.setPlace(dto.getPlace().trim());
        post.setOccurTime(dto.getOccurTime());
        post.setContact(blankToNull(dto.getContact()));
        post.setSecretFeature(blankToNull(dto.getSecretFeature()));
    }

    private void saveTags(Long postId, List<Long> tagIds) {
        List<ItemTag> validTags = tagService.listByIds(tagIds);
        for (ItemTag tag : validTags) {
            ItemTagRel rel = new ItemTagRel();
            rel.setPostId(postId);
            rel.setTagId(tag.getId());
            tagRelMapper.insert(rel);
        }
    }

    private void saveImages(Long postId, List<String> paths) {
        if (paths == null || paths.isEmpty()) {
            return;
        }
        for (String path : paths) {
            if (path == null || path.isBlank()) {
                continue;
            }
            ItemImage image = new ItemImage();
            image.setPostId(postId);
            image.setPath(path.trim());
            imageMapper.insert(image);
        }
    }

    private Long currentUserId() {
        return UserContext.get() == null ? null : UserContext.get().getUserId();
    }

    private String blankToNull(String value) {
        return value == null || value.isBlank() ? null : value.trim();
    }
}
