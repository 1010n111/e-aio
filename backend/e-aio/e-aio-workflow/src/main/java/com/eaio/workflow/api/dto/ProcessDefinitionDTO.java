package com.eaio.workflow.api.dto;

import java.time.Instant;
import java.util.Map;

/**
 * 流程定义版本 DTO（P1-6 册 5.2）。列表与版本清单省略 {@code bpmnXml}，详情携带完整 XML。
 */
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
