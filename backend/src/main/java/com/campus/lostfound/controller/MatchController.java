package com.campus.lostfound.controller;

import com.campus.lostfound.auth.RequireRole;
import com.campus.lostfound.common.Constants;
import com.campus.lostfound.common.R;
import com.campus.lostfound.dto.EvaluationVO;
import com.campus.lostfound.service.MatchService;
import lombok.RequiredArgsConstructor;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

/**
 * 匹配效果评估接口（基于人工标注的模拟数据）
 */
@RestController
@RequestMapping("/api/match")
@RequiredArgsConstructor
public class MatchController {

    private final MatchService matchService;

    /**
     * 运行匹配效果评估，返回准确率、精确率、召回率、F1 值与 Top-3 命中率。
     * 仅管理员可执行，便于在测试阶段检查权重与阈值是否合理。
     */
    @RequireRole(Constants.ROLE_ADMIN)
    @GetMapping("/evaluate")
    public R<EvaluationVO> evaluate() {
        return R.ok(matchService.evaluate());
    }
}
