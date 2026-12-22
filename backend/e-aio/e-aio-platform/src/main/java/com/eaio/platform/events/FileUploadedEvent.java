package com.eaio.platform.events;

import java.time.Instant;

public record FileUploadedEvent(
        String eventId,
        Instant occurredAt,
        long fileId,
        String bizType,
        Long bizId,
        long sizeBytes,
        String sha256,
        Long uploaderId,
        long uploaderOrgId) implements PlatformEvent {
}
