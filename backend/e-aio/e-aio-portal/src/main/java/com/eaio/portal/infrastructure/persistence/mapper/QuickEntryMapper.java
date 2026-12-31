package com.eaio.portal.infrastructure.persistence.mapper;

import com.baomidou.mybatisplus.core.mapper.BaseMapper;
import com.eaio.portal.infrastructure.persistence.entity.QuickEntryEntity;
import org.apache.ibatis.annotations.Mapper;
import org.springframework.stereotype.Repository;

@Mapper
@Repository("portalQuickEntryMapper")
public interface QuickEntryMapper extends BaseMapper<QuickEntryEntity> {
}
