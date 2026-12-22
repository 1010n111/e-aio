package com.eaio.platform.api.dto;

import java.time.Instant;

public record EventDeliveryDTO(
        String eventId,
        String eventType,
        String status,
        int attemptCount,
        int maxAttempt,
        Instant nextRetryTime,
        String lastError,
        String traceId,
        Instant createdAt,
        Instant finishTime,
        String payloadPreview) {
}
