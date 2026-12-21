package com.eaio.audit.api.dto;

import java.math.BigDecimal;
import java.time.Instant;
import java.util.UUID;

public record AuditAlertDTO(
        long id,
        String ruleCode,
        int level,
        String fingerprint,
        String subjectKey,
        String chainKey,
        UUID eventUid,
        Instant windowStart,
        BigDecimal hitValue,
        String detail,
        String notifyStatus,
        String ackStatus,
        Long ackBy,
        Instant ackAt,
        Instant createdAt) {
}
