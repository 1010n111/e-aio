package com.eaio.workflow.api.dto;

import java.time.Instant;
import java.util.Map;

public record ProcessDefinitionDTO(
        Long id,
        String defKey,
        String name,
        String category,
        Integer defVersion,
        String status,
        String flowableDefId,
        String bpmnXml,
        Map<String, Object> variableSchema,
        String bizResourceCode,
        String description,
        Instant publishedAt,
        Long publishedBy,
        Integer version,
        Instant createdAt,
        Instant updatedAt) {
}
