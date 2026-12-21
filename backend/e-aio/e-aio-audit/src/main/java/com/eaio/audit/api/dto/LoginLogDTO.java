package com.eaio.audit.api.dto;

import com.eaio.audit.api.AuditResult;
import com.eaio.audit.api.LoginType;
import java.time.Instant;
import java.util.UUID;

public record LoginLogDTO(
        long id,
        UUID eventUid,
        Instant occurredAt,
        String username,
        Long userId,
        LoginType loginType,
        AuditResult result,
        String failReason,
        String ip,
        String device,
        String sessionId,
        String traceId) {
}
