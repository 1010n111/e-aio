package com.eaio.iam.api.dto;

import jakarta.validation.constraints.NotBlank;

public record LogoutCmd(
        @NotBlank String refreshToken) {
}
