package com.eaio.mdm.infrastructure.persistence.mapper;

import com.baomidou.mybatisplus.core.mapper.BaseMapper;
import com.eaio.mdm.domain.config.MdCategory;
import org.apache.ibatis.annotations.Mapper;

@Mapper
public interface MdCategoryMapper extends BaseMapper<MdCategory> {
}
