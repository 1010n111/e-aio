package com.eaio.iam.api.dto;

public record RoleQuery(
        String keyword,
        String roleType,
        String status,
        int pageNum,
        int pageSize,
        String orderBy) {
}
