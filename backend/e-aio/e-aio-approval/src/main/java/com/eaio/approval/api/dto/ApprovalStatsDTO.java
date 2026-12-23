package com.eaio.approval.api.dto;

import java.util.List;

import com.eaio.workflow.api.dto.DefStatDTO;

public record ApprovalStatsDTO(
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
