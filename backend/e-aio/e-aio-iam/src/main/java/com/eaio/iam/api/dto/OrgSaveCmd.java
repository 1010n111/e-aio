package com.eaio.iam.api.dto;

import jakarta.validation.constraints.NotBlank;

public record OrgSaveCmd(
        Long id,
        @NotBlank String code,
        @NotBlank String name,
        String shortName,
        @NotBlank String nodeType,
        Long parentId,
        Long managerUserId,
        Integer sortOrder,
        String description) {
}
