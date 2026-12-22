package com.eaio.workflow.api.dto;

import java.time.Instant;

public record OutboxEventDTO(
        Long id,
        String eventId,
        String eventType,
        String status,
        Integer retryCount,
        String lastError,
        Instant occurredAt,
        Instant publishedAt) {
}
