package com.eaio.iam.api.dto;

public record PermissionDTO(
        Long id,
        String code,
        String name,
        String permType,
        Long parentId,
        String module,
        String routePath,
        String icon,
        int sortOrder) {
}
