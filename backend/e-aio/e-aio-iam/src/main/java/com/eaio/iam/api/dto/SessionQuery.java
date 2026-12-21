package com.eaio.iam.api.dto;

public record SessionQuery(
        Long userId,
        String status,
        String keyword,
        int pageNum,
        int pageSize,
        String orderBy) {
}
