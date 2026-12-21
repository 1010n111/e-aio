package com.eaio.iam.api.dto;

import jakarta.validation.constraints.NotBlank;

public record PermissionCodeCmd(
        @NotBlank String code) {
}
