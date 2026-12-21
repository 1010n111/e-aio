package com.eaio.iam.api.dto;

public record OrgQuery(
        String keyword,
        String nodeType,
        String lifecycle,
        Long parentId,
        int pageNum,
        int pageSize,
        String orderBy) {
}
