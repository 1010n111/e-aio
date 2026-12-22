package com.eaio.approval.api.dto;

import java.time.Instant;

public record ApprovalTaskQuery(
        String bizType,
        String title,
        Long orgId,
        Boolean overdueOnly,
        Instant createdFrom,
        Instant createdTo,
        int pageNum,
        int pageSize) {
}
