package com.eaio.workflow.api.dto;

import java.time.Instant;

public record TaskQuery(
        String bizType,
        String defKey,
        String status,
        String source,
        Long assigneeId,
        Long orgId,
        String keyword,
        Boolean overdueOnly,
        Instant createdFrom,
        Instant createdTo,
        int pageNum,
        int pageSize) {
}
