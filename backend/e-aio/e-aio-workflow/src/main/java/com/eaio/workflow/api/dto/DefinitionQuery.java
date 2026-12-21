package com.eaio.workflow.api.dto;

/**
 * 流程定义分页查询（P1-6 册 5.2）。
 */
public record DefinitionQuery(
        String defKey,
        String category,
        String status,
        String keyword,
        int pageNum,
        int pageSize) {
}
