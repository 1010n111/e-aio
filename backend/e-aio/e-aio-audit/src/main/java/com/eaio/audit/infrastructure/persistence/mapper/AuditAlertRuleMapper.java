package com.eaio.audit.infrastructure.persistence.mapper;

import com.baomidou.mybatisplus.core.mapper.BaseMapper;
import com.eaio.audit.infrastructure.persistence.entity.AlertRuleEntity;
import org.apache.ibatis.annotations.Mapper;

@Mapper
public interface AuditAlertRuleMapper extends BaseMapper<AlertRuleEntity> {
}
