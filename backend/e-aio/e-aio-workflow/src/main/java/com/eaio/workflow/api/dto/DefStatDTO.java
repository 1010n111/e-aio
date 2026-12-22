package com.eaio.workflow.api.dto;

public record DefStatDTO(
        String defKey,
        String name,
        long started,
        long approved,
        long pending,
        long overdue,
        Double avgDurationSeconds) {
}
