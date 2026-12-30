package com.eaio.oa.event;

import java.time.Instant;

import com.eaio.common.id.IdGenerator;
import com.eaio.common.json.JsonUtils;
import com.eaio.oa.api.events.DocUploadedEvent;
import org.springframework.boot.autoconfigure.condition.ConditionalOnProperty;
import org.springframework.stereotype.Component;

@Component
@ConditionalOnProperty(name = "spring.datasource.url")
public class OutboxAppender {

    public static final String EVENT_TYPE_DOC_UPLOADED = "DocUploadedEvent";
    public static final String AGGREGATE_TYPE_DOC = "DOC";
    public static final String STATUS_PENDING = "PENDING";

    private final OutboxMapper outboxMapper;
    private final IdGenerator idGenerator;

    public OutboxAppender(OutboxMapper outboxMapper, IdGenerator idGenerator) {
        this.outboxMapper = outboxMapper;
        this.idGenerator = idGenerator;
    }

    public OutboxEvent append(DocUploadedEvent event) {
        Instant now = Instant.now();
        OutboxEvent row = new OutboxEvent();
        row.setId(idGenerator.nextId());
        row.setEventId(event.eventId());
        row.setEventType(EVENT_TYPE_DOC_UPLOADED);
        row.setAggregateType(AGGREGATE_TYPE_DOC);
        row.setAggregateId(event.docId());
        row.setPayloadJson(JsonUtils.toJson(event));
        row.setStatus(STATUS_PENDING);
        row.setAttempts(0);
        row.setNextRetryAt(null);
        row.setLastError(null);
        row.setOccurredAt(event.occurredAt() == null ? now : event.occurredAt());
        row.setCreatedAt(now);
        outboxMapper.insert(row);
        return row;
    }
}
