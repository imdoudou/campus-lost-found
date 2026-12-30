package com.campus.lostfound.dto;

import lombok.Data;

import java.time.LocalDateTime;

/**
 * 寻物线索展示对象
 */
@Data
public class ClueVO {

    private Long id;
    private Long postId;
    private String postTitle;
    private Long userId;
    private String userName;
    private String content;
    private String contact;
    private LocalDateTime createTime;
}
