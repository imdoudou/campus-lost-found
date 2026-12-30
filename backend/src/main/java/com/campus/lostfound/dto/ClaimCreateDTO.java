package com.campus.lostfound.dto;

import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Size;
import lombok.Data;

/**
 * 认领申请提交参数
 */
@Data
public class ClaimCreateDTO {

    @NotNull(message = "请选择要认领的招领记录")
    private Long postId;

    @NotBlank(message = "请填写核验描述")
    @Size(min = 10, max = 1000, message = "核验描述需为 10-1000 字，请尽量描述物品的特殊特征")
    private String verifyDesc;

    @Size(max = 100, message = "联系方式不能超过 100 字")
    private String contact;
}
