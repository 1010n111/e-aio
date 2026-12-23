package com.eaio.approval.api.dto;

import java.time.Instant;

public record ApprovalInstanceDTO(
        Long instanceId,
        String bizType,
        String bizId,
        String title,
        Long orgId,
        Long initiatorId,
        String status,
        String result,
        String currentNodeName,
        Instant startedAt,
        Instant endedAt) {
}
