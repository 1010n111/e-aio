package com.eaio.approval.infrastructure.persistence.mapper;

import org.apache.ibatis.annotations.Mapper;

import com.baomidou.mybatisplus.core.mapper.BaseMapper;
import com.eaio.approval.domain.rule.ApprovalRule;

@Mapper
public interface ApprovalRuleMapper extends BaseMapper<ApprovalRule> {
}
