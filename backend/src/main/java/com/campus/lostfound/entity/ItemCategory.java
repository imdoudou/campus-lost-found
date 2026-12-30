package com.campus.lostfound.entity;

import com.baomidou.mybatisplus.annotation.IdType;
import com.baomidou.mybatisplus.annotation.TableId;
import com.baomidou.mybatisplus.annotation.TableName;
import jakarta.validation.constraints.NotBlank;
import lombok.Data;

import java.time.LocalDateTime;

/**
 * 物品分类实体
 */
@Data
@TableName("item_category")
public class ItemCategory {

    @TableId(type = IdType.AUTO)
    private Long id;

    /** 分类名称 */
    @NotBlank(message = "分类名称不能为空")
    private String name;

    /** 排序号 */
    private Integer sort;

    /** 状态：1 启用 / 0 停用 */
    private Integer status;

    private LocalDateTime createTime;
}
