package com.eaio.platform.api.dto;

public record AuditRecord(
        String action,
        String resource,
        Long fileId,
        String bizType,
        Long bizId,
        Long operatorId,
        Long orgId,
        String result,
        Long sizeBytes,
        String sha256,
        String traceId) {
}
