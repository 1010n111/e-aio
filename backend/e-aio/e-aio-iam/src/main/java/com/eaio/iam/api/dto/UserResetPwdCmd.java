package com.eaio.iam.api.dto;

import jakarta.validation.constraints.NotNull;

public record UserResetPwdCmd(
        @NotNull Long userId) {
}
