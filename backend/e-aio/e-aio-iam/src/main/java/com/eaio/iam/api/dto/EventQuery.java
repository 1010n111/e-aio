package com.eaio.iam.api.dto;

import java.time.Instant;

public record EventQuery(
        String status,
        String eventType,
        Instant from,
        Instant to,
        int pageNum,
        int pageSize,
        String orderBy) {
}
