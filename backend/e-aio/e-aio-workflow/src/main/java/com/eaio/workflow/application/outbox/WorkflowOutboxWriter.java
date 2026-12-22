package com.eaio.workflow.application.outbox;

import java.time.Instant;
import java.util.LinkedHashMap;
import java.util.Map;

import com.eaio.common.id.IdGenerator;
import com.eaio.common.json.JsonUtils;
import com.eaio.workflow.api.events.ProcessCompletedEvent;
import com.eaio.workflow.domain.outbox.WorkflowOutboxEvent;
import com.eaio.workflow.infrastructure.persistence.mapper.WorkflowOutboxEventMapper;
import org.springframework.boot.autoconfigure.condition.ConditionalOnProperty;
import org.springframework.stereotype.Component;

@Component
@ConditionalOnProperty(name = "spring.datasource.url")
public class WorkflowOutboxWriter {

    public static final String EVENT_TYPE = "ProcessCompletedEvent";
    public static final String AGGREGATE_TYPE = "PROCESS_INSTANCE";

    private final WorkflowOutboxEventMapper outboxMapper;
    private final IdGenerator idGenerator;

    public WorkflowOutboxWriter(WorkflowOutboxEventMapper outboxMapper, IdGenerator idGenerator) {
        this.outboxMapper = outboxMapper;
        this.idGenerator = idGenerator;
    }

    public void write(ProcessCompletedEvent event) {
        Instant now = Instant.now();
        WorkflowOutboxEvent row = new WorkflowOutboxEvent();
        row.setId(idGenerator.nextId());
        row.setEventId(event.eventId());
        row.setEventType(EVENT_TYPE);
        row.setAggregateType(AGGREGATE_TYPE);
        row.setAggregateId(String.valueOf(event.instanceId()));
        row.setPayloadJson(JsonUtils.toJson(payload(event)));
        row.setOrgId(event.orgId());
        row.setOperatorId(event.operatorId());
        row.setStatus("PENDING");
        row.setRetryCount(0);
        row.setAwaitingConsumer(false);
        row.setOccurredAt(event.occurredAt());
        row.setCreatedAt(now);
        outboxMapper.insert(row);
    }

    private static Map<String, Object> payload(ProcessCompletedEvent event) {
        Map<String, Object> payload = new LinkedHashMap<>();
        payload.put("eventId", event.eventId());
        payload.put("occurredAt", event.occurredAt() == null ? null : event.occurredAt().toString());
        payload.put("instanceId", event.instanceId());
        payload.put("defKey", event.defKey());
        payload.put("defVersion", event.defVersion());
        payload.put("bizType", event.bizType());
        payload.put("bizId", event.bizId());
        payload.put("source", event.source());
        payload.put("status", event.status());
        payload.put("result", event.result());
        payload.put("initiatorId", event.initiatorId());
        payload.put("orgId", event.orgId());
        payload.put("operatorId", event.operatorId());
        payload.put("reason", event.reason());
        payload.put("endedAt", event.endedAt() == null ? null : event.endedAt().toString());
        return payload;
    }
}
