package com.eaio.platform.events;

import java.time.Instant;

public record DictChangedEvent(
        String eventId,
        Instant occurredAt,
        String typeCode,
        String itemValue,
        String action,
        long operatorId) implements PlatformEvent {
}
