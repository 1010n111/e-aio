package com.eaio.platform.api.dto;

import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Positive;

public record FileUrlCmd(
        @NotNull Long fileId,
        @Positive Integer expireSeconds) {
}
