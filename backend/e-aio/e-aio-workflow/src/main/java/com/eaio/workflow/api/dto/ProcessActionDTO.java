package com.eaio.workflow.api.dto;

import java.time.Instant;
import java.util.Map;

public record ProcessActionDTO(
        Long id,
        String action,
        String nodeKey,
        Long operatorId,
        String comment,
        Map<String, Object> detail,
        Instant createdAt) {
}
