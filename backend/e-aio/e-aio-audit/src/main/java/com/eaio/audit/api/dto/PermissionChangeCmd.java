package com.eaio.audit.api.dto;

import com.eaio.audit.api.AuditResult;
import java.time.Instant;
import java.util.Map;
import java.util.UUID;

public record PermissionChangeCmd(
        UUID eventUid,
        String chainKey,
        Instant occurredAt,
        Long operatorId,
        String operatorName,
        Long orgId,
        Long targetUserId,
        Long targetRoleId,
        Long targetOrgId,
        String changeType,
        String objectType,
        String objectId,
        Map<String, Object> beforeSnapshot,
        Map<String, Object> afterSnapshot,
        AuditResult result,
        Integer errorCode,
        String summary,
        String traceId,
        String idempotencyKey) {
}
