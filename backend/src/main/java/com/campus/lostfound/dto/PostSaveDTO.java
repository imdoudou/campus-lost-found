package com.campus.lostfound.dto;

import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Size;
import lombok.Data;

import java.time.LocalDateTime;
import java.util.ArrayList;
import java.util.List;

/**
 * 失物 / 招领信息发布与修改参数
 */
@Data
public class PostSaveDTO {

    /** 修改时传入记录ID */
    private Long id;

    @NotNull(message = "请选择物品分类")
    private Long categoryId;

    @NotBlank(message = "请选择信息类型")
    private String postType;

    @NotBlank(message = "物品名称不能为空")
    @Size(max = 100, message = "物品名称不能超过 100 字")
    private String title;

    @NotBlank(message = "物品描述不能为空")
    @Size(max = 1000, message = "物品描述不能超过 1000 字")
    private String description;

    private String color;

    private String brand;

    private String modelNo;

    @NotBlank(message = "地点不能为空")
    @Size(max = 100, message = "地点不能超过 100 字")
    private String place;

    @NotNull(message = "请选择丢失或拾获时间")
    private LocalDateTime occurTime;

    @Size(max = 100, message = "联系方式不能超过 100 字")
    private String contact;

    @Size(max = 500, message = "核验特征不能超过 500 字")
    private String secretFeature;

    /** 标签ID集合（本项目的核心匹配依据，建议至少选择 2 个） */
    private List<Long> tagIds = new ArrayList<>();

    /** 已上传图片的相对路径集合 */
    private List<String> images = new ArrayList<>();
}
