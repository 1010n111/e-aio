package com.eaio.approval.api.events;

import java.time.Instant;

public record ApprovalCompletedEvent(
        String eventId,
        Instant occurredAt,
        Long instanceId,
        String bizType,
        String bizId,
        String result,
        Long initiatorId,
        Long orgId,
        Long operatorId,
        Instant completedAt) {
}
