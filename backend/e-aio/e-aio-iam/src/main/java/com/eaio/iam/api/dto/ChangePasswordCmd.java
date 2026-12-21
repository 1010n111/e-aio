package com.eaio.iam.api.dto;

import jakarta.validation.constraints.NotBlank;

public record ChangePasswordCmd(
        @NotBlank String oldPassword,
        @NotBlank String newPassword) {
}
