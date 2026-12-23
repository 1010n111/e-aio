package com.eaio.workflow.infrastructure.persistence.mapper;

import org.apache.ibatis.annotations.Mapper;

import com.baomidou.mybatisplus.core.mapper.BaseMapper;
import com.eaio.workflow.domain.definition.ProcessNode;

@Mapper
public interface ProcessNodeMapper extends BaseMapper<ProcessNode> {
}
