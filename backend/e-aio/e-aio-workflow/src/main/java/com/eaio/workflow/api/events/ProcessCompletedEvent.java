package com.eaio.workflow.api.events;

import java.time.Instant;

public record ProcessCompletedEvent(
        String eventId,
        Instant occurredAt,
        Long instanceId,
        String defKey,
        Integer defVersion,
        String bizType,
        String bizId,
        String source,
        String status,
        String result,
        Long initiatorId,
        Long orgId,
        Long operatorId,
        String reason,
        Instant endedAt) {
}
