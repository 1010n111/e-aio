package com.eaio.iam.api.dto;

import java.util.List;

public record SoDRuleSaveCmd(
        Long id,
        String code,
        String name,
        String severity,
        String scopeType,
        Long orgId,
        Boolean enforce,
        String status,
        List<SodPermissionGroupDTO> groups,
        String description) {
}
