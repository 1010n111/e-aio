package com.eaio.platform.events;

import java.time.Instant;

public record JobFailedEvent(
        String eventId,
        Instant occurredAt,
        String jobCode,
        long runId,
        int attempt,
        int failCount,
        String errorMessage,
        String traceId) implements PlatformEvent {

    public JobFailedEvent(String eventId, Instant occurredAt, String jobCode, long runId, int attempt,
            String errorMessage, String traceId) {
        this(eventId, occurredAt, jobCode, runId, attempt, Math.max(1, attempt), errorMessage, traceId);
    }
}
