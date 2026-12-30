package com.campus.lostfound.algorithm;

import lombok.Data;

import java.time.LocalDateTime;
import java.util.ArrayList;
import java.util.List;

/**
 * 匹配算法的输入项：把一条物品记录中参与比较的字段抽取出来，
 * 使算法本身不依赖数据库，便于单独测试。
 */
@Data
public class MatchItem {

    private Long postId;

    private Long categoryId;

    /** 分类名称（用于判断兼容类别） */
    private String categoryName;

    private String postType;

    private String title;

    private String description;

    private String color;

    private String brand;

    private String modelNo;

    private String place;

    private LocalDateTime occurTime;

    /** 标签名称集合，本项目最核心的匹配依据 */
    private List<String> tags = new ArrayList<>();

    public static MatchItem of(com.campus.lostfound.dto.PostVO vo, List<String> tags) {
        MatchItem item = new MatchItem();
        item.setPostId(vo.getId());
        item.setCategoryId(vo.getCategoryId());
        item.setCategoryName(vo.getCategoryName());
        item.setPostType(vo.getPostType());
        item.setTitle(vo.getTitle());
        item.setDescription(vo.getDescription());
        item.setColor(vo.getColor());
        item.setBrand(vo.getBrand());
        item.setModelNo(vo.getModelNo());
        item.setPlace(vo.getPlace());
        item.setOccurTime(vo.getOccurTime());
        item.setTags(tags == null ? new ArrayList<>() : tags);
        return item;
    }
}
