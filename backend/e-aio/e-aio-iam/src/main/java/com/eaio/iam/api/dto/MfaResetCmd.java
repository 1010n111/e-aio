package com.eaio.iam.api.dto;

import jakarta.validation.constraints.NotNull;

public record MfaResetCmd(
        @NotNull Long userId,
        String reason) {
}
