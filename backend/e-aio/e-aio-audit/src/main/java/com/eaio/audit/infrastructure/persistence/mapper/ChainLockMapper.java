package com.eaio.audit.infrastructure.persistence.mapper;

import org.apache.ibatis.annotations.Mapper;
import org.apache.ibatis.annotations.Param;
import org.apache.ibatis.annotations.Select;

@Mapper
public interface ChainLockMapper {
    @Select("SELECT 1 FROM (SELECT pg_advisory_xact_lock(hashtext(#{chainKey}))) locked")
    Integer lock(@Param("chainKey") String chainKey);
}
