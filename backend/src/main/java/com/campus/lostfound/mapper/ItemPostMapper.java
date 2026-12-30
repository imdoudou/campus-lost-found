package com.campus.lostfound.mapper;

import com.baomidou.mybatisplus.core.mapper.BaseMapper;
import com.baomidou.mybatisplus.core.metadata.IPage;
import com.campus.lostfound.dto.PostQueryDTO;
import com.campus.lostfound.dto.PostVO;
import com.campus.lostfound.entity.ItemPost;
import org.apache.ibatis.annotations.Mapper;
import org.apache.ibatis.annotations.Param;
import org.apache.ibatis.annotations.Select;

import java.time.LocalDateTime;
import java.util.List;
import java.util.Map;

/**
 * 物品信息数据访问接口（含信息搜索筛选与数据统计查询）
 */
@Mapper
public interface ItemPostMapper extends BaseMapper<ItemPost> {

    /**
     * 分页条件查询（信息搜索与筛选模块）
     */
    @Select("<script>" +
            "SELECT p.*, c.name AS categoryName, u.real_name AS publisherName, u.username AS publisherUsername " +
            "FROM item_post p " +
            "LEFT JOIN item_category c ON p.category_id = c.id " +
            "LEFT JOIN sys_user u ON p.user_id = u.id " +
            "<where>" +
            "<if test='q.postType != null and !q.postType.isEmpty()'> AND p.post_type = #{q.postType}</if>" +
            "<if test='q.categoryId != null'> AND p.category_id = #{q.categoryId}</if>" +
            "<if test='q.userId != null'> AND p.user_id = #{q.userId}</if>" +
            "<if test='q.keyword != null and !q.keyword.isEmpty()'> AND (p.title LIKE CONCAT('%', #{q.keyword}, '%') " +
            "   OR p.description LIKE CONCAT('%', #{q.keyword}, '%') " +
            "   OR p.place LIKE CONCAT('%', #{q.keyword}, '%') " +
            "   OR p.brand LIKE CONCAT('%', #{q.keyword}, '%') " +
            "   OR p.color LIKE CONCAT('%', #{q.keyword}, '%'))</if>" +
            "<if test='q.place != null and !q.place.isEmpty()'> AND p.place LIKE CONCAT('%', #{q.place}, '%')</if>" +
            "<if test='q.tagId != null'> AND EXISTS (SELECT 1 FROM item_tag_rel r WHERE r.post_id = p.id AND r.tag_id = #{q.tagId})</if>" +
            "<if test='q.startTime != null'> AND p.occur_time &gt;= #{q.startTime}</if>" +
            "<if test='q.endTime != null'> AND p.occur_time &lt;= #{q.endTime}</if>" +
            "<if test='q.status != null and !q.status.isEmpty()'> AND p.status = #{q.status}</if>" +
            "<if test='(q.status == null or q.status.isEmpty()) and q.onlyValid != null and q.onlyValid'> AND p.status = 'APPROVED'</if>" +
            "</where>" +
            "<choose>" +
            "<when test=\"q.orderBy == 'oldest'\"> ORDER BY p.create_time ASC</when>" +
            "<when test=\"q.orderBy == 'occur'\"> ORDER BY p.occur_time DESC, p.create_time DESC</when>" +
            "<when test=\"q.orderBy == 'hot'\"> ORDER BY p.view_count DESC, p.create_time DESC</when>" +
            "<otherwise> ORDER BY p.create_time DESC</otherwise>" +
            "</choose>" +
            "</script>")
    IPage<PostVO> selectPostPage(IPage<PostVO> page, @Param("q") PostQueryDTO q);

    /**
     * 查询单条记录详情（含分类名称与发布者）
     */
    @Select("SELECT p.*, c.name AS categoryName, u.real_name AS publisherName, u.username AS publisherUsername " +
            "FROM item_post p " +
            "LEFT JOIN item_category c ON p.category_id = c.id " +
            "LEFT JOIN sys_user u ON p.user_id = u.id " +
            "WHERE p.id = #{id}")
    PostVO selectPostDetail(@Param("id") Long id);

    /**
     * 参与匹配的候选记录：指定类型、已审核通过且处于有效状态
     */
    @Select("<script>" +
            "SELECT p.*, c.name AS categoryName, u.real_name AS publisherName, u.username AS publisherUsername " +
            "FROM item_post p " +
            "LEFT JOIN item_category c ON p.category_id = c.id " +
            "LEFT JOIN sys_user u ON p.user_id = u.id " +
            "WHERE p.post_type = #{postType} AND p.status = 'APPROVED' " +
            "AND p.claim_status &lt;&gt; 'FINISHED' " +
            "<if test='excludeId != null'> AND p.id &lt;&gt; #{excludeId}</if>" +
            "</script>")
    List<PostVO> selectMatchCandidates(@Param("postType") String postType, @Param("excludeId") Long excludeId);

    // ------------------------------------------------------------------
    // 数据统计（数据统计模块）
    // ------------------------------------------------------------------

    /** 各分类的有效记录数量 */
    @Select("SELECT c.name AS `name`, COUNT(*) AS `value` FROM item_post p " +
            "JOIN item_category c ON p.category_id = c.id " +
            "WHERE p.status = 'APPROVED' GROUP BY c.id, c.name ORDER BY `value` DESC")
    List<Map<String, Object>> countByCategory();

    /** 各分类分别统计失物与招领数量 */
    @Select("SELECT c.name AS `name`, p.post_type AS `type`, COUNT(*) AS `value` FROM item_post p " +
            "JOIN item_category c ON p.category_id = c.id " +
            "WHERE p.status = 'APPROVED' GROUP BY c.id, c.name, p.post_type ORDER BY c.sort")
    List<Map<String, Object>> countByCategoryAndType();

    /** 地点分布（前 10） */
    @Select("SELECT p.place AS `name`, COUNT(*) AS `value` FROM item_post p " +
            "WHERE p.status = 'APPROVED' AND p.place IS NOT NULL AND p.place <> '' " +
            "GROUP BY p.place ORDER BY `value` DESC LIMIT 10")
    List<Map<String, Object>> countByPlace();

    /** 信息发布趋势（按天） */
    // 注意：本注解未使用 <script> 包裹，其中的比较运算符必须写成原生符号，
    // 不能写成 HTML 实体（&gt;=），否则不会被 MyBatis 解码而直接拼进 SQL 造成语法错误。
    @Select("SELECT DATE_FORMAT(p.create_time, '%Y-%m-%d') AS `name`, p.post_type AS `type`, COUNT(*) AS `value` " +
            "FROM item_post p WHERE p.create_time >= #{start} " +
            "GROUP BY `name`, p.post_type ORDER BY `name`")
    List<Map<String, Object>> countByDate(@Param("start") LocalDateTime start);

    /** 按状态统计记录数量 */
    @Select("SELECT p.post_type AS `type`, p.status AS `status`, COUNT(*) AS `value` " +
            "FROM item_post p GROUP BY p.post_type, p.status")
    List<Map<String, Object>> countByTypeAndStatus();

    /** 已通过审核的记录数 */
    @Select("SELECT COUNT(*) FROM item_post WHERE status = 'APPROVED'")
    long countApproved();

    /** 已完成归还的记录数（无论记录最终处于已关闭还是已审核状态） */
    @Select("SELECT COUNT(*) FROM item_post WHERE claim_status = 'FINISHED'")
    long countFinishedReturns();

    /** 待审核记录数 */
    @Select("SELECT COUNT(*) FROM item_post WHERE status = 'PENDING'")
    long countPending();

    /** 最常被使用的标签（Top 10），体现标签在平台中的使用情况 */
    @Select("SELECT t.name AS `name`, COUNT(*) AS `value` FROM item_tag_rel r " +
            "JOIN item_tag t ON r.tag_id = t.id JOIN item_post p ON r.post_id = p.id " +
            "WHERE p.status = 'APPROVED' GROUP BY t.id, t.name ORDER BY `value` DESC LIMIT 10")
    List<Map<String, Object>> countByTag();
}
