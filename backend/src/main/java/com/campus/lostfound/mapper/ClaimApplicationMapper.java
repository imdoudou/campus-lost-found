package com.campus.lostfound.mapper;

import com.baomidou.mybatisplus.core.mapper.BaseMapper;
import com.baomidou.mybatisplus.core.metadata.IPage;
import com.campus.lostfound.dto.ClaimQueryDTO;
import com.campus.lostfound.dto.ClaimVO;
import com.campus.lostfound.entity.ClaimApplication;
import org.apache.ibatis.annotations.Mapper;
import org.apache.ibatis.annotations.Param;
import org.apache.ibatis.annotations.Select;

import java.util.List;

/**
 * 认领申请数据访问接口
 */
@Mapper
public interface ClaimApplicationMapper extends BaseMapper<ClaimApplication> {

    /**
     * 认领申请分页查询（关联招领记录与用户信息）
     */
    @Select("<script>" +
            "SELECT a.id, a.post_id, a.applicant_id, a.verify_desc, a.contact, a.status, a.audit_opinion, " +
            "       a.auditor_id, a.create_time, a.audit_time, " +
            "       p.title AS postTitle, p.post_type AS postType, p.user_id AS postPublisherId, " +
            "       u.real_name AS applicantName, au.real_name AS auditorName " +
            "FROM claim_application a " +
            "LEFT JOIN item_post p ON a.post_id = p.id " +
            "LEFT JOIN sys_user u ON a.applicant_id = u.id " +
            "LEFT JOIN sys_user au ON a.auditor_id = au.id " +
            "<where>" +
            "<if test='q.status != null and !q.status.isEmpty()'> AND a.status = #{q.status}</if>" +
            "<if test='q.applicantId != null'> AND a.applicant_id = #{q.applicantId}</if>" +
            "<if test='q.publisherId != null'> AND p.user_id = #{q.publisherId}</if>" +
            "<if test='q.postId != null'> AND a.post_id = #{q.postId}</if>" +
            "<if test='q.keyword != null and !q.keyword.isEmpty()'> AND p.title LIKE CONCAT('%', #{q.keyword}, '%')</if>" +
            "</where>" +
            " ORDER BY a.create_time DESC" +
            "</script>")
    IPage<ClaimVO> selectClaimPage(IPage<ClaimVO> page, @Param("q") ClaimQueryDTO q);

    /**
     * 查询指定招领记录下所有未被撤销的申请（用于重复申请校验）
     */
    @Select("SELECT * FROM claim_application WHERE post_id = #{postId} " +
            "AND status IN ('PENDING', 'APPROVED', 'FINISHED') ORDER BY create_time DESC")
    List<ClaimApplication> selectActiveClaims(@Param("postId") Long postId);

    /**
     * 判断某用户是否已对某招领记录提交过未撤销的申请
     */
    @Select("SELECT COUNT(*) FROM claim_application WHERE post_id = #{postId} AND applicant_id = #{userId} " +
            "AND status IN ('PENDING', 'APPROVED', 'FINISHED')")
    long countActiveClaimByUser(@Param("postId") Long postId, @Param("userId") Long userId);

    /** 按状态统计申请数量 */
    @Select("SELECT status AS `name`, COUNT(*) AS `value` FROM claim_application GROUP BY status")
    List<java.util.Map<String, Object>> countByStatus();
}
