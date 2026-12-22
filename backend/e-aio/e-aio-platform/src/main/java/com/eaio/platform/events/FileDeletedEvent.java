package com.eaio.platform.events;

import java.time.Instant;

public record FileDeletedEvent(
        String eventId,
        Instant occurredAt,
        long fileId,
        Long operatorId) implements PlatformEvent {
}
