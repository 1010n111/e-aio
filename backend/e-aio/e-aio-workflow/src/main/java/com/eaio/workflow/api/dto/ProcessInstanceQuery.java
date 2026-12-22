package com.eaio.workflow.api.dto;

import java.time.Instant;

public record ProcessInstanceQuery(
        String bizType,
        String bizId,
        String defKey,
        String status,
        Long initiatorId,
        Long orgId,
        String source,
        String keyword,
        Instant startedFrom,
        Instant startedTo,
        int pageNum,
        int pageSize) {
}
