package com.eaio.workflow.infrastructure.persistence.mapper;

import org.apache.ibatis.annotations.Mapper;
import org.apache.ibatis.annotations.Param;
import org.apache.ibatis.annotations.Select;

import com.baomidou.mybatisplus.core.mapper.BaseMapper;
import com.eaio.workflow.domain.definition.ProcessDefinition;

@Mapper
public interface ProcessDefinitionMapper extends BaseMapper<ProcessDefinition> {

    @Select("select coalesce(max(def_version), 0) from eaio_workflow.process_definition "
            + "where def_key = #{defKey} and deleted = false")
    int maxVersion(@Param("defKey") String defKey);
}
