package com.eaio.audit.infrastructure.persistence.mapper;

import org.apache.ibatis.annotations.Mapper;
import org.apache.ibatis.annotations.Param;
import org.apache.ibatis.annotations.Select;

@Mapper
public interface ChainLockMapper {
    @Select("SELECT pg_advisory_xact_lock(hashtext(#{chainKey}))")
    void lock(@Param("chainKey") String chainKey);
}
