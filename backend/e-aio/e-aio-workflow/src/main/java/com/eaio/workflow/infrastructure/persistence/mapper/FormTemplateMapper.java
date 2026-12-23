package com.eaio.workflow.infrastructure.persistence.mapper;

import org.apache.ibatis.annotations.Mapper;

import com.baomidou.mybatisplus.core.mapper.BaseMapper;
import com.eaio.workflow.domain.form.FormTemplate;

@Mapper
public interface FormTemplateMapper extends BaseMapper<FormTemplate> {
}
