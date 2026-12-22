package com.eaio.workflow.api.dto;

public record FormTemplateQuery(
        String formKey,
        String status,
        String keyword,
        int pageNum,
        int pageSize) {
}
