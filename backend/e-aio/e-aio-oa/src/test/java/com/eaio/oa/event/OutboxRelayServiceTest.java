package com.eaio.oa.event;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyInt;
import static org.mockito.ArgumentMatchers.anyLong;
import static org.mockito.ArgumentMatchers.anyString;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.ArgumentMatchers.isNull;
import static org.mockito.Mockito.doThrow;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

import java.time.Instant;
import java.time.temporal.ChronoUnit;
import java.util.List;

import com.eaio.common.json.JsonUtils;
import com.eaio.oa.api.events.DocUploadedEvent;
import com.eaio.oa.support.OaProperties;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.mockito.ArgumentCaptor;
import org.springframework.context.ApplicationEventPublisher;

class OutboxRelayServiceTest {

    private OutboxMapper outboxMapper;
    private ApplicationEventPublisher eventPublisher;
    private OaProperties properties;
    private OutboxRelayService relayService;

    @BeforeEach
    void setUp() {
        outboxMapper = mock(OutboxMapper.class);
        eventPublisher = mock(ApplicationEventPublisher.class);
        properties = new OaProperties();
        relayService = new OutboxRelayService(outboxMapper, eventPublisher, properties);
    }

    @Test
    void publishesEventAndMarksPublished() {
        DocUploadedEvent event = event("evt-1", 1);
        OutboxEvent row = row(1L, "evt-1", JsonUtils.toJson(event), 0);
        when(outboxMapper.selectPendingForUpdate()).thenReturn(List.of(row));

        int count = relayService.relayOnce();

        assertThat(count).isOne();
        ArgumentCaptor<DocUploadedEvent> captor = ArgumentCaptor.forClass(DocUploadedEvent.class);
        verify(eventPublisher).publishEvent(captor.capture());
        assertThat(captor.getValue().eventId()).isEqualTo("evt-1");
        verify(outboxMapper).markPublished(1L);
        verify(outboxMapper, never()).markFailed(anyLong(), anyInt(), any(), anyString(), anyString());
    }

    @Test
    void noSubscriberStillMarksPublished() {
        OutboxEvent row = row(2L, "evt-2", JsonUtils.toJson(event("evt-2", 1)), 0);
        when(outboxMapper.selectPendingForUpdate()).thenReturn(List.of(row));

        relayService.relayOnce();

        verify(outboxMapper).markPublished(2L);
    }

    @Test
    void listenerFailureSchedulesBackoff() {
        OutboxEvent row = row(3L, "evt-3", JsonUtils.toJson(event("evt-3", 1)), 0);
        when(outboxMapper.selectPendingForUpdate()).thenReturn(List.of(row));
        doThrow(new RuntimeException("listener boom")).when(eventPublisher).publishEvent(any(Object.class));

        relayService.relayOnce();

        ArgumentCaptor<Instant> nextRetry = ArgumentCaptor.forClass(Instant.class);
        verify(outboxMapper).markFailed(eq(3L), eq(1), nextRetry.capture(), anyString(), eq("PENDING"));
        Instant expected = Instant.now().plus(60, ChronoUnit.SECONDS);
        assertThat(Math.abs(nextRetry.getValue().getEpochSecond() - expected.getEpochSecond())).isLessThan(5);
        verify(outboxMapper, never()).markPublished(anyLong());
    }

    @Test
    void reachesDeadAfterMaxAttempts() {
        OutboxEvent row = row(4L, "evt-4", JsonUtils.toJson(event("evt-4", 1)), 4);
        when(outboxMapper.selectPendingForUpdate()).thenReturn(List.of(row));
        doThrow(new RuntimeException("always fail")).when(eventPublisher).publishEvent(any(Object.class));

        relayService.relayOnce();

        verify(outboxMapper).markFailed(eq(4L), eq(5), isNull(), anyString(), eq("DEAD"));
    }

    @Test
    void invalidPayloadGoesFailurePathWithoutPublishing() {
        OutboxEvent row = row(5L, "evt-5", "{broken-json", 0);
        when(outboxMapper.selectPendingForUpdate()).thenReturn(List.of(row));

        relayService.relayOnce();

        verify(eventPublisher, never()).publishEvent(any(Object.class));
        verify(outboxMapper).markFailed(eq(5L), eq(1), any(), anyString(), eq("PENDING"));
    }

    @Test
    void unknownEventTypeGoesFailurePath() {
        OutboxEvent row = row(6L, "evt-6", "{}", 0);
        row.setEventType("OtherEvent");
        when(outboxMapper.selectPendingForUpdate()).thenReturn(List.of(row));

        relayService.relayOnce();

        verify(eventPublisher, never()).publishEvent(any(Object.class));
        verify(outboxMapper).markFailed(eq(6L), eq(1), any(), anyString(), eq("PENDING"));
    }

    @Test
    void missingRequiredFieldsGoesFailurePath() {
        DocUploadedEvent incomplete = new DocUploadedEvent("evt-7", null, 22L, "a.pdf", 1L, 100L, 1,
                Instant.now());
        OutboxEvent row = row(7L, "evt-7", JsonUtils.toJson(incomplete), 0);
        when(outboxMapper.selectPendingForUpdate()).thenReturn(List.of(row));

        relayService.relayOnce();

        verify(eventPublisher, never()).publishEvent(any(Object.class));
        verify(outboxMapper).markFailed(eq(7L), eq(1), any(), anyString(), eq("PENDING"));
    }

    private static OutboxEvent row(Long id, String eventId, String payload, int attempts) {
        OutboxEvent row = new OutboxEvent();
        row.setId(id);
        row.setEventId(eventId);
        row.setEventType(OutboxAppender.EVENT_TYPE_DOC_UPLOADED);
        row.setAggregateType(OutboxAppender.AGGREGATE_TYPE_DOC);
        row.setAggregateId(11L);
        row.setPayloadJson(payload);
        row.setStatus("PENDING");
        row.setAttempts(attempts);
        return row;
    }

    private static DocUploadedEvent event(String eventId, int versionNo) {
        return new DocUploadedEvent(eventId, 11L, 22L, "a.pdf", 1L, 100L, versionNo, Instant.now());
    }
}
