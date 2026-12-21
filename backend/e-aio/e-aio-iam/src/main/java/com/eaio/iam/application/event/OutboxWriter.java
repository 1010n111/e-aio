package com.eaio.iam.application.event;

import com.eaio.common.id.IdGenerator;
import com.eaio.iam.infrastructure.persistence.entity.EventOutbox;
import com.eaio.iam.infrastructure.persistence.mapper.EventOutboxMapper;
import org.springframework.boot.autoconfigure.condition.ConditionalOnProperty;
import org.springframework.stereotype.Component;

import java.time.Instant;

@Component
@ConditionalOnProperty(name = "spring.datasource.url")
public class OutboxWriter {

    private final EventOutboxMapper outboxMapper;
    private final IdGenerator idGenerator;

    public OutboxWriter(EventOutboxMapper outboxMapper, IdGenerator idGenerator) {
        this.outboxMapper = outboxMapper;
        this.idGenerator = idGenerator;
    }

    public void publish(String eventType, String aggregateType, String aggregateId,
                        String payloadJson, Long orgId, Long operatorId) {
        publish(java.util.UUID.randomUUID().toString(), eventType, aggregateType, aggregateId,
                payloadJson, orgId, operatorId);
    }

    public void publish(String eventId, String eventType, String aggregateType, String aggregateId,
                        String payloadJson, Long orgId, Long operatorId) {
        Instant now = Instant.now();
        EventOutbox row = new EventOutbox();
        row.setId(idGenerator.nextId());
        row.setEventId(eventId);
        row.setEventType(eventType);
        row.setAggregateType(aggregateType);
        row.setAggregateId(aggregateId);
        row.setPayloadJson(payloadJson);
        row.setOrgId(orgId);
        row.setOperatorId(operatorId);
        row.setStatus("PENDING");
        row.setRetryCount(0);
        row.setAwaitingConsumer(false);
        row.setOccurredAt(now);
        row.setCreatedAt(now);
        outboxMapper.insert(row);
    }

    public static String quote(String value) {
        if (value == null) {
            return "null";
        }
        return "\"" + value.replace("\\", "\\\\").replace("\"", "\\\"") + "\"";
    }
}
