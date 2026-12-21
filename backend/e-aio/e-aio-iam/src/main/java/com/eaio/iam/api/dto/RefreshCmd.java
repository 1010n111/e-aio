package com.eaio.iam.api.dto;

import jakarta.validation.constraints.NotBlank;

public record RefreshCmd(
        @NotBlank String refreshToken,
        Long orgId) {
}
