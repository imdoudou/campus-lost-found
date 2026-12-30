package com.campus.lostfound.mapper;

import com.baomidou.mybatisplus.core.mapper.BaseMapper;
import com.campus.lostfound.entity.MatchGroundTruth;
import org.apache.ibatis.annotations.Mapper;

/**
 * 匹配测试人工标注数据访问接口
 */
@Mapper
public interface MatchGroundTruthMapper extends BaseMapper<MatchGroundTruth> {
}
