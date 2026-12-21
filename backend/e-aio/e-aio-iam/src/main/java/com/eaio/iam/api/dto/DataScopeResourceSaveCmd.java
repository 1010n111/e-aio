package com.eaio.iam.api.dto;

import java.util.List;

public record DataScopeResourceSaveCmd(
        Long id,
        String resourceCode,
        String resourceName,
        List<String> scopeTypes,
        String orgColumn,
        String ownerColumn,
        String deptColumn,
        Boolean enabled) {
}
