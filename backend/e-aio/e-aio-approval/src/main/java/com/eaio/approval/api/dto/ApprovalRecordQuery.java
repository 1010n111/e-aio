package com.eaio.approval.api.dto;

import java.time.Instant;

public record ApprovalRecordQuery(
        Long instanceId,
        String action,
        Long operatorId,
        Instant from,
        Instant to,
        int pageNum,
        int pageSize) {
}
