package com.eaio.workflow.api.dto;

import java.time.Instant;

public record TaskStatsQuery(
        String bizType,
        String defKey,
        Long orgId,
        String source,
        Instant from,
        Instant to) {
}
