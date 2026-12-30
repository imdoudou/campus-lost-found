package com.campus.lostfound.mapper;

import com.baomidou.mybatisplus.core.mapper.BaseMapper;
import com.campus.lostfound.entity.ItemCategory;
import org.apache.ibatis.annotations.Mapper;

/**
 * 物品分类数据访问接口
 */
@Mapper
public interface ItemCategoryMapper extends BaseMapper<ItemCategory> {
}
