package com.campus.lostfound.entity;

import com.baomidou.mybatisplus.annotation.IdType;
import com.baomidou.mybatisplus.annotation.TableId;
import com.baomidou.mybatisplus.annotation.TableName;
import lombok.Data;

import java.time.LocalDateTime;

/**
 * 公告实体
 */
@Data
@TableName("announcement")
public class Announcement {

    @TableId(type = IdType.AUTO)
    private Long id;

    private String title;

    private String content;

    /** 公告配图（广告图）访问路径，为空则只显示文字公告 */
    private String imageUrl;

    /** 点击配图后的跳转链接，可为空（空则打开公告详情） */
    private String linkUrl;

    private Long adminId;

    /** 状态：1 已发布 / 0 已下架 */
    private Integer status;

    private LocalDateTime createTime;

    private LocalDateTime updateTime;
}
