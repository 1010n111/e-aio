package com.eaio.iam.api.dto;

public record FieldPermissionDTO(
        String resourceCode,
        String fieldName,
        boolean visible,
        boolean editable,
        String maskType) {
}
