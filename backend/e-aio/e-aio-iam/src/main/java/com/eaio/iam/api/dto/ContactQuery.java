package com.eaio.iam.api.dto;


public record ContactQuery(
        String keyword,
        Long orgId,
        Boolean includeSubOrg,
        String positionCode,
        int pageNum,
        int pageSize,
        String orderBy) {
}
