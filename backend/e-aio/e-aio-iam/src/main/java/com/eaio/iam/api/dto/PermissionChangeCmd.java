package com.eaio.iam.api.dto;

import java.time.Instant;

public record PermissionChangeCmd(
        String changeType,
        String subjectType,
        Long subjectId,
        String beforeJson,
        String afterJson,
        Long operatorId,
        Long orgId,
        String ip,
        String userAgent,
        String traceId,
        Instant occurredAt) {
}
