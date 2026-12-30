package com.campus.lostfound.mapper;

import com.baomidou.mybatisplus.core.mapper.BaseMapper;
import com.campus.lostfound.dto.ClueVO;
import com.campus.lostfound.entity.ClueRecord;
import org.apache.ibatis.annotations.Mapper;
import org.apache.ibatis.annotations.Param;
import org.apache.ibatis.annotations.Select;

import java.util.List;

/**
 * 寻物线索数据访问接口
 */
@Mapper
public interface ClueRecordMapper extends BaseMapper<ClueRecord> {

    /**
     * 查询某条失物记录下的全部线索
     */
    @Select("SELECT c.id, c.post_id, p.title AS postTitle, c.user_id, " +
            "       COALESCE(u.real_name, u.username) AS userName, c.content, c.contact, c.create_time " +
            "FROM clue_record c " +
            "LEFT JOIN item_post p ON c.post_id = p.id " +
            "LEFT JOIN sys_user u ON c.user_id = u.id " +
            "WHERE c.post_id = #{postId} ORDER BY c.create_time DESC")
    List<ClueVO> selectByPostId(@Param("postId") Long postId);

    /**
     * 查询指定用户提交的线索
     */
    @Select("SELECT c.id, c.post_id, p.title AS postTitle, c.user_id, " +
            "       COALESCE(u.real_name, u.username) AS userName, c.content, c.contact, c.create_time " +
            "FROM clue_record c " +
            "LEFT JOIN item_post p ON c.post_id = p.id " +
            "LEFT JOIN sys_user u ON c.user_id = u.id " +
            "WHERE c.user_id = #{userId} ORDER BY c.create_time DESC")
    List<ClueVO> selectByUserId(@Param("userId") Long userId);
}
