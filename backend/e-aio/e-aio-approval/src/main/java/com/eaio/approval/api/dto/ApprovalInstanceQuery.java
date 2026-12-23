package com.eaio.approval.api.dto;

import java.time.Instant;

public record ApprovalInstanceQuery(
        String bizType,
        String title,
        String status,
        Instant startedFrom,
        Instant startedTo,
        int pageNum,
        int pageSize) {
}
