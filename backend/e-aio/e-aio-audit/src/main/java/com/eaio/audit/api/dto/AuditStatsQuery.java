package com.eaio.audit.api.dto;

import com.eaio.audit.api.AuditAction;
import com.eaio.audit.api.AuditStatsGroup;
import java.time.Instant;
import java.util.List;

public record AuditStatsQuery(
        Instant from,
        Instant to,
        AuditStatsGroup groupBy,
        List<Long> orgIds,
        List<String> modules,
        List<AuditAction> actions) {
}
