package com.eaio.approval.infrastructure.persistence.mapper;

import org.apache.ibatis.annotations.Insert;
import org.apache.ibatis.annotations.Mapper;

import com.baomidou.mybatisplus.core.mapper.BaseMapper;
import com.eaio.approval.domain.outbox.ApprovalConsumeRecord;

@Mapper
public interface ApprovalConsumeRecordMapper extends BaseMapper<ApprovalConsumeRecord> {

    @Insert("INSERT INTO eaio_approval.event_consume_record (id, event_id, consumer, business_id, created_at) "
            + "VALUES (#{id}, #{eventId}, #{consumer}, #{businessId}, #{createdAt}) "
            + "ON CONFLICT (event_id, consumer, coalesce(business_id, '')) DO NOTHING")
    int insertIgnore(ApprovalConsumeRecord row);
}
