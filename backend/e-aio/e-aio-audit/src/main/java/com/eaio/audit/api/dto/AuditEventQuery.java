package com.eaio.audit.api.dto;

import com.eaio.audit.api.AuditAction;
import com.eaio.audit.api.AuditResult;
import java.time.Instant;
import java.util.List;

public record AuditEventQuery(
        Instant from,
        Instant to,
        List<Long> operatorIds,
        List<Long> orgIds,
        List<String> modules,
        List<AuditAction> actions,
        String objectType,
        String objectId,
        AuditResult result,
        String traceId,
        String idempotencyKey,
        String keyword,
        String chainKey,
        Long chainFromSeq,
        Long chainToSeq,
        int pageNum,
        int pageSize,
        String sortBy,
        String sortOrder) {
}
