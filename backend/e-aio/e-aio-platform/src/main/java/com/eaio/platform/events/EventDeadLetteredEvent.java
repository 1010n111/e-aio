package com.eaio.platform.events;

import java.time.Instant;

public record EventDeadLetteredEvent(
        String eventId,
        Instant occurredAt,
        String originalEventId,
        String eventType,
        int attemptCount,
        String lastError,
        String traceId) implements InternalFactEvent {
}
