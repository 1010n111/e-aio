package com.eaio.iam.api.dto;

public record FieldPermissionListQuery(
        String resourceCode,
        Long roleId) {
}
