package com.eaio.iam.application.event;

import java.time.Instant;

public record OutboxEvent(String eventId, String eventType, String aggregateType, String aggregateId,
                          String payloadJson, Long orgId, Long operatorId, Instant occurredAt) {
}
