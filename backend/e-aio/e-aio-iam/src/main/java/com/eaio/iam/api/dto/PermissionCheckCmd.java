package com.eaio.iam.api.dto;

import jakarta.validation.constraints.NotBlank;

public record PermissionCheckCmd(
        @NotBlank String permissionCode) {
}
