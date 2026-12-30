package com.campus.lostfound.dto;

import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Size;
import lombok.Data;

/**
 * 提供寻物线索参数（针对失物记录）
 */
@Data
public class ClueCreateDTO {

    @NotNull(message = "请选择失物记录")
    private Long postId;

    @NotBlank(message = "请填写线索内容")
    @Size(min = 5, max = 1000, message = "线索内容需为 5-1000 字")
    private String content;

    @Size(max = 100, message = "联系方式不能超过 100 字")
    private String contact;
}
