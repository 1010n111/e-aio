package com.eaio.audit.api.dto;

import com.eaio.audit.api.AuditResult;
import com.eaio.audit.api.LoginType;
import java.time.Instant;
import java.util.UUID;

public record LoginAuditCmd(
        UUID eventUid,
        String chainKey,
        Instant occurredAt,
        String username,
        Long userId,
        LoginType loginType,
        AuditResult result,
        String failReason,
        String ip,
        String device,
        String sessionId,
        String userAgent,
        String traceId) {
}
