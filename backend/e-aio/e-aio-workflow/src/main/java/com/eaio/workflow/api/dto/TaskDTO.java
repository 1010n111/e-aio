package com.eaio.workflow.api.dto;

import java.time.Instant;
import java.util.Map;

public record TaskDTO(
        Long id,
        Long instanceId,
        String nodeKey,
        String nodeName,
        Long assigneeId,
        Long assigneeOrgId,
        String status,
        String action,
        Instant dueAt,
        Instant completedAt,
        Integer version,
        String defKey,
        Integer defVersion,
        String bizType,
        String bizId,
        String title,
        Map<String, Object> summary,
        String bizUrl,
        String source,
        Long initiatorId,
        Long orgId,
        Instant startedAt) {
}
