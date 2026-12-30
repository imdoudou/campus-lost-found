package com.campus.lostfound.mapper;

import com.baomidou.mybatisplus.core.mapper.BaseMapper;
import com.campus.lostfound.entity.Announcement;
import org.apache.ibatis.annotations.Mapper;

/**
 * 公告数据访问接口
 */
@Mapper
public interface AnnouncementMapper extends BaseMapper<Announcement> {
}
