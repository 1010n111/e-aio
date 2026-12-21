package com.eaio.iam.api.dto;

import java.util.List;

public record SoDRuleDTO(
        Long id,
        String code,
        String name,
        String severity,
        String scopeType,
        Long orgId,
        boolean enforce,
        String status,
        List<SodPermissionGroupDTO> groups) {
}
