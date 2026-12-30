package com.campus.lostfound.mapper;

import com.baomidou.mybatisplus.core.mapper.BaseMapper;
import com.campus.lostfound.entity.ItemTag;
import org.apache.ibatis.annotations.Mapper;

/**
 * 物品标签数据访问接口
 */
@Mapper
public interface ItemTagMapper extends BaseMapper<ItemTag> {
}
