package com.campus.lostfound.dto;

import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Size;
import lombok.Data;

/**
 * 认领申请审核参数
 */
@Data
public class ClaimAuditDTO {

    @NotNull(message = "缺少申请ID")
    private Long id;

    /** 审核结果：APPROVED 通过 / REJECTED 拒绝 / FINISHED 确认归还完成 */
    @NotBlank(message = "请选择审核结果")
    private String status;

    @Size(max = 500, message = "审核意见不能超过 500 字")
    private String auditOpinion;
}
