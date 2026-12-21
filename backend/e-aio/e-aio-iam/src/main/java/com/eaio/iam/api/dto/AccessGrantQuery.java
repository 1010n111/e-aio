package com.eaio.iam.api.dto;

public record AccessGrantQuery(
        Long granteeUserId,
        String resourceCode,
        String status,
        int pageNum,
        int pageSize,
        String orderBy) {
}
