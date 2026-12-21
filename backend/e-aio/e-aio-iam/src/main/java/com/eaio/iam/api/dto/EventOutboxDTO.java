package com.eaio.iam.api.dto;

import java.time.Instant;

public record EventOutboxDTO(
        String eventId,
        String eventType,
        String aggregateType,
        String aggregateId,
        String payloadJson,
        String status,
        Instant occurredAt,
        Long orgId,
        Long operatorId,
        int retryCount,
        Instant nextRetryAt,
        Instant publishedAt,
        String lastError,
        Boolean awaitingConsumer,
        Instant createdAt) {
}
