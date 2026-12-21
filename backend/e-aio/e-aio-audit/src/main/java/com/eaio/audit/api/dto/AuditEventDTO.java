package com.eaio.audit.api.dto;

import com.eaio.audit.api.AuditAction;
import com.eaio.audit.api.AuditResult;
import java.time.Instant;
import java.util.Map;
import java.util.UUID;

public record AuditEventDTO(
        long id,
        UUID eventUid,
        String chainKey,
        long chainSeq,
        Instant occurredAt,
        Long operatorId,
        String operatorName,
        Long orgId,
        String module,
        AuditAction action,
        String objectType,
        String objectId,
        String summary,
        Map<String, Object> beforeValue,
        Map<String, Object> afterValue,
        AuditResult result,
        Integer errorCode,
        String ip,
        String userAgent,
        String traceId,
        String requestPath,
        Integer durationMs,
        String source,
        String prevHash,
        String rowHash,
        String hashAlgo,
        Instant createdAt) {
}
