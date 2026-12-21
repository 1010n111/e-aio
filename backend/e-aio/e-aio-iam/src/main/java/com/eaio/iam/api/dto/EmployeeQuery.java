package com.eaio.iam.api.dto;

public record EmployeeQuery(
        String keyword,
        Long orgId,
        String status,
        int pageNum,
        int pageSize,
        String orderBy) {
}
