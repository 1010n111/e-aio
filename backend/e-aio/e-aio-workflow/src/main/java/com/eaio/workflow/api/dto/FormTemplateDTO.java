package com.eaio.workflow.api.dto;

import java.time.Instant;
import java.util.List;
import java.util.Map;

public record FormTemplateDTO(
        Long id,
        String formKey,
        String name,
        Integer formVersion,
        String status,
        Map<String, Object> schemaJson,
        Map<String, Object> uiSchemaJson,
        String description,
        Instant publishedAt,
        Integer version,
        List<String> bindings) {
}
