package com.eaio.approval.infrastructure.persistence.mapper;

import org.apache.ibatis.annotations.Mapper;

import com.baomidou.mybatisplus.core.mapper.BaseMapper;
import com.eaio.approval.domain.record.ApprovalRecord;

@Mapper
public interface ApprovalRecordMapper extends BaseMapper<ApprovalRecord> {
}
