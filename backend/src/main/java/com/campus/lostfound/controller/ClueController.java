package com.campus.lostfound.controller;

import com.campus.lostfound.auth.PublicAccess;
import com.campus.lostfound.auth.RequireRole;
import com.campus.lostfound.common.Constants;
import com.campus.lostfound.common.R;
import com.campus.lostfound.dto.ClueCreateDTO;
import com.campus.lostfound.dto.ClueVO;
import com.campus.lostfound.service.ClueService;
import jakarta.validation.Valid;
import lombok.RequiredArgsConstructor;
import org.springframework.web.bind.annotation.*;

import java.util.List;

/**
 * 寻物线索接口
 */
@RestController
@RequestMapping("/api/clue")
@RequiredArgsConstructor
public class ClueController {

    private final ClueService clueService;

    /** 为失物记录提供线索 */
    @PostMapping
    public R<Long> create(@Valid @RequestBody ClueCreateDTO dto) {
        return R.ok("线索已提交，感谢你的帮助", clueService.create(dto));
    }

    /** 查看某条失物记录的线索 */
    @PublicAccess
    @GetMapping("/list/{postId}")
    public R<List<ClueVO>> list(@PathVariable Long postId) {
        return R.ok(clueService.listByPost(postId));
    }

    /** 我提交过的线索 */
    @GetMapping("/my")
    public R<List<ClueVO>> my() {
        return R.ok(clueService.myClues());
    }

    /** 删除违规线索（管理员） */
    @RequireRole(Constants.ROLE_ADMIN)
    @DeleteMapping("/{id}")
    public R<Void> delete(@PathVariable Long id) {
        clueService.delete(id);
        return R.ok("删除成功", null);
    }
}
