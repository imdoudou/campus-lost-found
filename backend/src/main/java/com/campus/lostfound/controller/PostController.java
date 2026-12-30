package com.campus.lostfound.controller;

import com.campus.lostfound.auth.PublicAccess;
import com.campus.lostfound.auth.RequireRole;
import com.campus.lostfound.auth.UserContext;
import com.campus.lostfound.common.Constants;
import com.campus.lostfound.common.PageResult;
import com.campus.lostfound.common.R;
import com.campus.lostfound.dto.*;
import com.campus.lostfound.service.ClueService;
import com.campus.lostfound.service.MatchService;
import com.campus.lostfound.service.PostService;
import jakarta.validation.Valid;
import lombok.RequiredArgsConstructor;
import org.springframework.web.bind.annotation.*;

import java.util.List;

/**
 * 失物信息管理 / 招领信息管理 / 信息搜索与筛选 / 物品特征匹配 接口
 */
@RestController
@RequestMapping("/api/post")
@RequiredArgsConstructor
public class PostController {

    private final PostService postService;
    private final MatchService matchService;
    private final ClueService clueService;

    /** 信息列表与条件筛选（仅展示已审核的有效信息） */
    @PublicAccess
    @GetMapping("/list")
    public R<PageResult<PostVO>> list(PostQueryDTO query) {
        return R.ok(postService.page(query));
    }

    /** 信息详情 */
    @PublicAccess
    @GetMapping("/detail/{id}")
    public R<PostVO> detail(@PathVariable Long id) {
        return R.ok(postService.detail(id, true));
    }

    /** 发布失物或招领信息 */
    @PostMapping
    public R<Long> create(@Valid @RequestBody PostSaveDTO dto) {
        dto.setId(null);
        return R.ok("信息已提交，请等待管理员审核", postService.save(dto));
    }

    /** 修改本人发布的信息（修改后需重新审核） */
    @PutMapping
    public R<Long> update(@Valid @RequestBody PostSaveDTO dto) {
        if (dto.getId() == null) {
            throw new com.campus.lostfound.common.BusinessException("缺少记录ID");
        }
        return R.ok("修改已提交，需重新审核", postService.save(dto));
    }

    /** 我的发布（含待审核、已驳回、已撤回等全部状态） */
    @GetMapping("/my")
    public R<PageResult<PostVO>> myPosts(PostQueryDTO query) {
        query.setUserId(UserContext.userId());
        query.setOnlyValid(false);
        return R.ok(postService.page(query));
    }

    /** 撤回本人发布的信息 */
    @PutMapping("/{id}/withdraw")
    public R<Void> withdraw(@PathVariable Long id) {
        postService.withdraw(id);
        return R.ok("已撤回该信息", null);
    }

    /** 删除信息（本人可删除已撤回/已驳回的信息，管理员可删除任意信息） */
    @DeleteMapping("/{id}")
    public R<Void> delete(@PathVariable Long id) {
        postService.delete(id);
        return R.ok("删除成功", null);
    }

    /** 后台：信息审核 */
    @RequireRole(Constants.ROLE_ADMIN)
    @PutMapping("/audit")
    public R<Void> audit(@Valid @RequestBody AuditDTO dto) {
        postService.audit(dto);
        return R.ok("审核完成", null);
    }

    /** 物品特征匹配：查看候选匹配结果（含匹配分数与匹配原因） */
    @PublicAccess
    @GetMapping("/candidates/{id}")
    public R<List<MatchResultVO>> candidates(@PathVariable Long id) {
        return R.ok(matchService.candidates(id));
    }

    /** 已持久化的候选匹配记录 */
    @PublicAccess
    @GetMapping("/match-history/{id}")
    public R<List<com.campus.lostfound.entity.MatchRecord>> matchHistory(@PathVariable Long id) {
        return R.ok(matchService.history(id));
    }

    /** 失物记录的寻物线索 */
    @PublicAccess
    @GetMapping("/clues/{id}")
    public R<List<ClueVO>> clues(@PathVariable Long id) {
        return R.ok(clueService.listByPost(id));
    }
}
