package com.eaio.iam.api.dto;

import java.util.List;

public record FieldPermissionSaveCmd(
        Long id,
        String resourceCode,
        String fieldName,
        Boolean visible,
        Boolean editable,
        String maskType,
        List<FieldPermissionDTO> items) {
}
