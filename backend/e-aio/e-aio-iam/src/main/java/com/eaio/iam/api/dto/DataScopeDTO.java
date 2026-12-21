package com.eaio.iam.api.dto;

import java.util.List;

public record DataScopeDTO(
        String resourceCode,
        String scopeType,
        String orgColumn,
        String ownerColumn,
        String deptColumn,
        List<Long> orgIds,
        Long ownerId,
        boolean deny,
        String source,
        List<String> businessIds) {
}
