package com.eaio.mdm.infrastructure.persistence.mapper;

import com.baomidou.mybatisplus.core.mapper.BaseMapper;
import com.eaio.mdm.domain.config.MdAttribute;
import org.apache.ibatis.annotations.Mapper;

@Mapper
public interface MdAttributeMapper extends BaseMapper<MdAttribute> {
}
