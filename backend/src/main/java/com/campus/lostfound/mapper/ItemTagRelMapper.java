package com.campus.lostfound.mapper;

import com.baomidou.mybatisplus.core.mapper.BaseMapper;
import com.campus.lostfound.entity.ItemTagRel;
import com.campus.lostfound.dto.PostTagVO;
import org.apache.ibatis.annotations.Mapper;
import org.apache.ibatis.annotations.Param;
import org.apache.ibatis.annotations.Select;

import java.util.List;

/**
 * 记录-标签关联数据访问接口
 */
@Mapper
public interface ItemTagRelMapper extends BaseMapper<ItemTagRel> {

    /**
     * 批量查询多条记录关联的标签（避免循环单条查询）
     */
    @Select("<script>" +
            "SELECT r.post_id AS postId, t.id AS tagId, t.name AS tagName, t.tag_group AS tagGroup " +
            "FROM item_tag_rel r JOIN item_tag t ON r.tag_id = t.id " +
            "WHERE r.post_id IN " +
            "<foreach collection='postIds' item='pid' open='(' separator=',' close=')'>#{pid}</foreach>" +
            " ORDER BY t.sort" +
            "</script>")
    List<PostTagVO> selectTagsByPostIds(@Param("postIds") List<Long> postIds);

    /**
     * 查询单条记录的标签
     */
    @Select("SELECT r.post_id AS postId, t.id AS tagId, t.name AS tagName, t.tag_group AS tagGroup " +
            "FROM item_tag_rel r JOIN item_tag t ON r.tag_id = t.id WHERE r.post_id = #{postId} ORDER BY t.sort")
    List<PostTagVO> selectTagsByPostId(@Param("postId") Long postId);
}
