package com.campus.lostfound.dto;

import jakarta.validation.constraints.NotNull;
import lombok.Data;

/**
 * 信息审核参数（后台管理）
 */
@Data
public class AuditDTO {

    @NotNull(message = "缺少记录ID")
    private Long id;

    /** 审核结果：APPROVED 通过 / REJECTED 驳回 */
    @NotNull(message = "请选择审核结果")
    private String status;

    private String auditOpinion;
}
