package com.eaio.iam.api.dto;

import java.util.List;

public record RoleDTO(
        Long id,
        String code,
        String name,
        Long parentId,
        String inheritMode,
        boolean template,
        Long orgScopeId,
        String roleType,
        String status,
        List<Long> permissionIds) {
}
