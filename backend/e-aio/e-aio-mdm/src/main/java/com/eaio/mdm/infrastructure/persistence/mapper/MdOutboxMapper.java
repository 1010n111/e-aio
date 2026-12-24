package com.eaio.mdm.infrastructure.persistence.mapper;

import com.baomidou.mybatisplus.core.mapper.BaseMapper;
import com.eaio.mdm.domain.event.MdOutbox;
import org.apache.ibatis.annotations.Mapper;

@Mapper
public interface MdOutboxMapper extends BaseMapper<MdOutbox> {
}
