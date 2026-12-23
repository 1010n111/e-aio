package com.eaio.workflow.api.dto;

public record DefinitionQuery(
        String defKey,
        String category,
        String status,
        String keyword,
        int pageNum,
        int pageSize) {
}
