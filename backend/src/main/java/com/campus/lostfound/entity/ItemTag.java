package com.campus.lostfound.entity;

import com.baomidou.mybatisplus.annotation.IdType;
import com.baomidou.mybatisplus.annotation.TableId;
import com.baomidou.mybatisplus.annotation.TableName;
import jakarta.validation.constraints.NotBlank;
import lombok.Data;

import java.time.LocalDateTime;

/**
 * 物品标签实体
 * <p>
 * 标签是本项目的核心匹配依据：发布者与寻找者填写的标签相似度越高，
 * 系统越倾向于推荐该条记录。
 */
@Data
@TableName("item_tag")
public class ItemTag {

    @TableId(type = IdType.AUTO)
    private Long id;

    /** 标签名称 */
    @NotBlank(message = "标签名称不能为空")
    private String name;

    /** 标签分组：COLOR / BRAND / SCENE / FEATURE */
    private String tagGroup;

    /** 排序号 */
    private Integer sort;

    /** 状态：1 启用 / 0 停用 */
    private Integer status;

    private LocalDateTime createTime;
}
