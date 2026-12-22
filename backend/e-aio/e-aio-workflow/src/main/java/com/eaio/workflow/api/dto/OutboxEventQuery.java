package com.eaio.workflow.api.dto;

import java.time.Instant;

public record OutboxEventQuery(
        String eventType,
        String status,
        Instant from,
        Instant to,
        int pageNum,
        int pageSize) {
}
