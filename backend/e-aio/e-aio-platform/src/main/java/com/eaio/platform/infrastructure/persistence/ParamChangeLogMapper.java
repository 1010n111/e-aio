package com.eaio.platform.infrastructure.persistence;

import com.baomidou.mybatisplus.core.mapper.BaseMapper;
import com.eaio.platform.domain.param.ParamChangeLogItem;
import org.apache.ibatis.annotations.Mapper;

@Mapper
public interface ParamChangeLogMapper extends BaseMapper<ParamChangeLogItem> {
}
