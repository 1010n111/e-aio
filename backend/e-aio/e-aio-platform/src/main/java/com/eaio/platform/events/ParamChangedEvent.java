package com.eaio.platform.events;

import java.time.Instant;

public record ParamChangedEvent(String eventId, Instant occurredAt, String changeType, String paramKey,
        String paramLevel, long ownerId) implements PlatformEvent {
}
