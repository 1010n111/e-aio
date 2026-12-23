package com.eaio.approval.application.outbox;

import java.time.Instant;

import com.eaio.approval.api.events.ApprovalCompletedEvent;
import com.eaio.approval.domain.outbox.ApprovalOutboxEvent;
import com.eaio.approval.infrastructure.persistence.mapper.ApprovalOutboxEventMapper;
import com.eaio.common.id.IdGenerator;
import com.eaio.common.json.JsonUtils;
import org.springframework.boot.autoconfigure.condition.ConditionalOnProperty;
import org.springframework.stereotype.Component;

@Component
@ConditionalOnProperty(name = "spring.datasource.url")
public class ApprovalOutboxWriter {

    public static final String EVENT_TYPE = "ApprovalCompletedEvent";
    public static final String AGGREGATE_TYPE = "APPROVAL_INSTANCE";
    private static final String STATUS_PENDING = "PENDING";

    private final ApprovalOutboxEventMapper outboxMapper;
    private final IdGenerator idGenerator;

    public ApprovalOutboxWriter(ApprovalOutboxEventMapper outboxMapper, IdGenerator idGenerator) {
        this.outboxMapper = outboxMapper;
        this.idGenerator = idGenerator;
    }

    public static String resultOf(String status, String workflowResult) {
        if ("COMPLETED".equals(status)) {
            return "APPROVED";
        }
        if ("TERMINATED".equals(status)) {
            return "REJECTED".equals(workflowResult) ? "REJECTED" : "TERMINATED";
        }
        if ("WITHDRAWN".equals(status)) {
            return "WITHDRAWN";
        }
        return workflowResult;
    }

    public boolean write(ApprovalCompletedEvent event) {
        Instant now = Instant.now();
        ApprovalOutboxEvent row = new ApprovalOutboxEvent();
        row.setId(idGenerator.nextId());
        row.setEventId(event.eventId());
        row.setEventType(EVENT_TYPE);
        row.setAggregateType(AGGREGATE_TYPE);
        row.setAggregateId(String.valueOf(event.instanceId()));
        row.setPayloadJson(JsonUtils.toJson(event));
        row.setOrgId(event.orgId());
        row.setOperatorId(event.operatorId());
        row.setStatus(STATUS_PENDING);
        row.setRetryCount(0);
        row.setAwaitingConsumer(false);
        row.setOccurredAt(event.occurredAt() == null ? now : event.occurredAt());
        row.setCreatedAt(now);
        return outboxMapper.insertIgnore(row) > 0;
    }
}
