package com.eaio.workflow.infrastructure.persistence.mapper;

import org.apache.ibatis.annotations.Mapper;
import org.apache.ibatis.annotations.Param;
import org.apache.ibatis.annotations.Select;

import com.baomidou.mybatisplus.core.mapper.BaseMapper;
import com.eaio.workflow.domain.instance.ProcessInstance;

@Mapper
public interface ProcessInstanceMapper extends BaseMapper<ProcessInstance> {

    @Select("SELECT id FROM eaio_workflow.process_instance WHERE id = #{id} AND deleted = 0 FOR UPDATE")
    Long lockById(@Param("id") long id);
}
