package com.eaio.audit.api.dto;

public record AuditStatsDTO(String key, long count, long failureCount) {
}
