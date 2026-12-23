package com.eaio.workflow.api.dto;

import java.util.List;

public record TaskStatsDTO(
        long totalStarted,
        long approved,
        long rejected,
        long withdrawn,
        long terminated,
        long pending,
        long overdue,
        Double avgDurationSeconds,
        Double p95DurationSeconds,
        List<DefStatDTO> byDefinition) {
}
