package com.eaio.iam.api.dto;

public record PositionQuery(
        String keyword,
        String status,
        int pageNum,
        int pageSize,
        String orderBy) {
}
