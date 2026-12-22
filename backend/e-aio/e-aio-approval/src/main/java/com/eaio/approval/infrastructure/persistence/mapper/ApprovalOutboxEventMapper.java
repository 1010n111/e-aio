package com.eaio.approval.infrastructure.persistence.mapper;

import org.apache.ibatis.annotations.Insert;
import org.apache.ibatis.annotations.Mapper;

import com.baomidou.mybatisplus.core.mapper.BaseMapper;
import com.eaio.approval.domain.outbox.ApprovalOutboxEvent;

@Mapper
public interface ApprovalOutboxEventMapper extends BaseMapper<ApprovalOutboxEvent> {

    @Insert("INSERT INTO eaio_approval.event_outbox (id, event_id, event_type, aggregate_type, aggregate_id, "
            + "payload_json, org_id, operator_id, status, retry_count, awaiting_consumer, occurred_at, created_at) "
            + "VALUES (#{id}, #{eventId}, #{eventType}, #{aggregateType}, #{aggregateId}, #{payloadJson}, "
            + "#{orgId}, #{operatorId}, #{status}, #{retryCount}, #{awaitingConsumer}, #{occurredAt}, #{createdAt}) "
            + "ON CONFLICT (event_id) DO NOTHING")
    int insertIgnore(ApprovalOutboxEvent row);
}
