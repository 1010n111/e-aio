package com.eaio.platform.api.dto;

import java.time.Instant;

public record JobRunDTO(
        long id,
        String jobCode,
        String triggerType,
        String status,
        int attempt,
        Instant startTime,
        Instant endTime,
        Integer durationMs,
        Instant nextRetryTime,
        String errorMessage,
        String traceId) {
}
