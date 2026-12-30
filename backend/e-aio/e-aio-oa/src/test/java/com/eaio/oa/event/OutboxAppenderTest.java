package com.eaio.oa.event;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

import java.time.Instant;

import com.eaio.common.id.IdGenerator;
import com.eaio.common.json.JsonUtils;
import com.eaio.oa.api.events.DocUploadedEvent;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.mockito.ArgumentCaptor;

class OutboxAppenderTest {

    private OutboxMapper outboxMapper;
    private IdGenerator idGenerator;
    private OutboxAppender appender;

    @BeforeEach
    void setUp() {
        outboxMapper = mock(OutboxMapper.class);
        idGenerator = mock(IdGenerator.class);
        when(idGenerator.nextId()).thenReturn(700L);
        appender = new OutboxAppender(outboxMapper, idGenerator);
    }

    @Test
    void appendWritesPendingRowWithEventContract() {
        Instant occurredAt = Instant.parse("2026-12-30T08:00:00Z");
        DocUploadedEvent event = new DocUploadedEvent("evt-1", 11L, 22L, "a.pdf", 1L, 100L, 1, occurredAt);

        OutboxEvent row = appender.append(event);

        assertThat(row.getId()).isEqualTo(700L);
        assertThat(row.getEventId()).isEqualTo("evt-1");
        assertThat(row.getEventType()).isEqualTo("DocUploadedEvent");
        assertThat(row.getAggregateType()).isEqualTo("DOC");
        assertThat(row.getAggregateId()).isEqualTo(11L);
        assertThat(row.getStatus()).isEqualTo("PENDING");
        assertThat(row.getAttempts()).isZero();
        assertThat(row.getNextRetryAt()).isNull();
        assertThat(row.getOccurredAt()).isEqualTo(occurredAt);
        assertThat(row.getPayloadJson()).isEqualTo(JsonUtils.toJson(event));
        verify(outboxMapper).insert(any(OutboxEvent.class));
        ArgumentCaptor<OutboxEvent> captor = ArgumentCaptor.forClass(OutboxEvent.class);
        verify(outboxMapper).insert(captor.capture());
        assertThat(captor.getValue().getEventId()).isEqualTo("evt-1");
    }

    @Test
    void appendFillsOccurredAtWhenMissing() {
        DocUploadedEvent event = new DocUploadedEvent("evt-2", 11L, 22L, "a.pdf", 1L, 100L, 1, null);

        OutboxEvent row = appender.append(event);

        assertThat(row.getOccurredAt()).isNotNull();
    }
}
