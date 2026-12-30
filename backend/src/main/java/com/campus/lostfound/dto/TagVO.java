package com.campus.lostfound.dto;

import lombok.AllArgsConstructor;
import lombok.Data;
import lombok.NoArgsConstructor;

/**
 * 标签展示对象
 */
@Data
@NoArgsConstructor
@AllArgsConstructor
public class TagVO {

    private Long id;
    private String name;
    /** 标签分组：COLOR / BRAND / SCENE / FEATURE */
    private String tagGroup;
}
