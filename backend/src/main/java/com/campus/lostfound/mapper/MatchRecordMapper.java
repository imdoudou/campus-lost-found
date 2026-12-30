package com.campus.lostfound.mapper;

import com.baomidou.mybatisplus.core.mapper.BaseMapper;
import com.campus.lostfound.entity.MatchRecord;
import org.apache.ibatis.annotations.Insert;
import org.apache.ibatis.annotations.Mapper;

/**
 * 匹配记录数据访问接口
 */
@Mapper
public interface MatchRecordMapper extends BaseMapper<MatchRecord> {

    /**
     * 写入或更新候选匹配记录（依靠 lost_post_id + found_post_id 唯一索引去重）
     */
    @Insert("INSERT INTO match_record (lost_post_id, found_post_id, score, detail, create_time) " +
            "VALUES (#{lostPostId}, #{foundPostId}, #{score}, #{detail}, NOW()) " +
            "ON DUPLICATE KEY UPDATE score = VALUES(score), detail = VALUES(detail), create_time = NOW()")
    int upsert(MatchRecord record);
}
