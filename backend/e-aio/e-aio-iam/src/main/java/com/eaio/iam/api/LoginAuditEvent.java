package com.eaio.iam.api;

import java.time.Instant;

public record LoginAuditEvent(
        String eventId,
        Instant occurredAt,
        String username,
        Long userId,
        String loginType,
        String result,
        String failReason,
        String ip,
        String device,
        String sessionId,
        String traceId,
        String userAgent) {
}
