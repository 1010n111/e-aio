package com.eaio.iam.api.dto;

public record AbacPolicyQuery(
        String keyword,
        String resourceCode,
        String effect,
        Boolean enabled,
        int pageNum,
        int pageSize,
        String orderBy) {
}
