package com.eaio.platform.events;

import java.time.Instant;

public record NoticePublishedEvent(
        String eventId,
        Instant occurredAt,
        long noticeId,
        String scopeType,
        Long publisherId) implements PlatformEvent {
}
