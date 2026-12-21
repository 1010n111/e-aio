package com.eaio.iam.api.dto;

public record PermissionQuery(
        String keyword,
        String module,
        String permType,
        int pageNum,
        int pageSize,
        String orderBy) {
}
