package com.campus.lostfound.dto;

import lombok.Data;

/**
 * 记录-标签关联查询结果行
 */
@Data
public class PostTagVO {

    private Long postId;
    private Long tagId;
    private String tagName;
    private String tagGroup;
}
