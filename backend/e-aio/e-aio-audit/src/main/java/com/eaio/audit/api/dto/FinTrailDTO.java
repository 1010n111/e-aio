package com.eaio.audit.api.dto;

import com.eaio.audit.api.AuditResult;
import com.eaio.audit.api.FinBizType;
import java.math.BigDecimal;
import java.time.Instant;
import java.util.Map;
import java.util.UUID;

public record FinTrailDTO(
        long id,
        UUID eventUid,
        String chainKey,
        long chainSeq,
        Instant occurredAt,
        FinBizType bizType,
        String bizId,
        String period,
        String action,
        BigDecimal amount,
        String currency,
        Long orgId,
        Long operatorId,
        String operatorName,
        String summary,
        Map<String, Object> detail,
        AuditResult result,
        String rowHash) {
}
