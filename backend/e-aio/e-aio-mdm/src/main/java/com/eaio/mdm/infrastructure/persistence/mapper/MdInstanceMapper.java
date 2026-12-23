package com.eaio.mdm.infrastructure.persistence.mapper;

import com.baomidou.mybatisplus.core.mapper.BaseMapper;
import com.eaio.mdm.domain.instance.MdInstance;
import org.apache.ibatis.annotations.Mapper;

@Mapper
public interface MdInstanceMapper extends BaseMapper<MdInstance> {
}
