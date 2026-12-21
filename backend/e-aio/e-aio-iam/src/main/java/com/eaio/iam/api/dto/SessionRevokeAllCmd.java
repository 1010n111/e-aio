package com.eaio.iam.api.dto;

import jakarta.validation.constraints.NotNull;

public record SessionRevokeAllCmd(
        @NotNull Long userId,
        String reason) {
}
