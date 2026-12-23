package com.eaio.approval.api.dto;

import java.time.Instant;
import java.util.Map;

public record ApprovalTaskDTO(
        Long taskId,
        Long instanceId,
        String nodeKey,
        String nodeName,
        String status,
        String action,
        Instant dueAt,
        Instant completedAt,
        String bizType,
        String bizId,
        String title,
        Map<String, Object> summary,
        String bizUrl,
        Long initiatorId,
        Long orgId,
        String source) {
}
