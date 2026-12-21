package com.eaio.iam.api.dto;

public record RoleSaveCmd(
        Long id,
        String code,
        String name,
        Long parentId,
        String inheritMode,
        Boolean template,
        Long orgScopeId,
        String description) {
}
