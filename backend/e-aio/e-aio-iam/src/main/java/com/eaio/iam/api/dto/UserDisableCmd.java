package com.eaio.iam.api.dto;

import jakarta.validation.constraints.NotNull;

public record UserDisableCmd(
        @NotNull Long userId,
        boolean disabled,
        String reason) {
}
