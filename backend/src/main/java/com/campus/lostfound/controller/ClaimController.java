package com.campus.lostfound.controller;

import com.campus.lostfound.common.PageResult;
import com.campus.lostfound.common.R;
import com.campus.lostfound.dto.ClaimAuditDTO;
import com.campus.lostfound.dto.ClaimCreateDTO;
import com.campus.lostfound.dto.ClaimQueryDTO;
import com.campus.lostfound.dto.ClaimVO;
import com.campus.lostfound.entity.ClaimApplication;
import com.campus.lostfound.service.ClaimService;
import jakarta.validation.Valid;
import lombok.RequiredArgsConstructor;
import org.springframework.web.bind.annotation.*;

import java.util.List;

/**
 * 认领申请与核验接口
 */
@RestController
@RequestMapping("/api/claim")
@RequiredArgsConstructor
public class ClaimController {

    private final ClaimService claimService;

    /** 提交认领申请 */
    @PostMapping
    public R<Long> apply(@Valid @RequestBody ClaimCreateDTO dto) {
        return R.ok("认领申请已提交，请等待核验", claimService.apply(dto));
    }

    /** 审核认领申请（招领发布者或管理员） */
    @PutMapping("/audit")
    public R<Void> audit(@Valid @RequestBody ClaimAuditDTO dto) {
        claimService.audit(dto);
        return R.ok("处理完成", null);
    }

    /** 撤销本人提交的申请 */
    @PutMapping("/{id}/cancel")
    public R<Void> cancel(@PathVariable Long id) {
        claimService.cancel(id);
        return R.ok("已撤销申请", null);
    }

    /** 分页查询认领申请（普通用户仅能查询与本人相关的记录） */
    @GetMapping("/list")
    public R<PageResult<ClaimVO>> list(ClaimQueryDTO query) {
        return R.ok(claimService.page(query));
    }

    /** 查看某条招领记录收到的有效申请（仅发布者与管理员） */
    @GetMapping("/active/{postId}")
    public R<List<ClaimApplication>> active(@PathVariable Long postId) {
        return R.ok(claimService.activeClaims(postId));
    }
}
