package com.eaio.iam.api.dto;

import jakarta.validation.constraints.NotNull;

public record UserUnlockCmd(
        @NotNull Long userId,
        String reason) {
}
