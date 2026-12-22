package com.eaio.workflow.api.dto;

import java.time.Instant;
import java.util.Map;

public record ProcessInstanceDTO(
        Long id,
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
        String status,
        String result,
        String currentNodeKey,
        String currentNodeName,
        Instant startedAt,
        Instant endedAt,
        Integer version) {
}
