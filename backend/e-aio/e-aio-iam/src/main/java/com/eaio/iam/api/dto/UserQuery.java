package com.eaio.iam.api.dto;

public record UserQuery(
        String keyword,
        String status,
        Long orgId,
        Boolean includeSubOrg,
        Boolean mfaEnabled,
        int pageNum,
        int pageSize,
        String orderBy) {
}
