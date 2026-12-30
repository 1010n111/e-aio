package com.eaio.oa.api.events;

import java.time.Instant;

public record DocUploadedEvent(
        String eventId,
        Long docId,
        Long fileId,
        String name,
        Long orgId,
        Long uploadedBy,
        Integer versionNo,
        Instant occurredAt) {
}
