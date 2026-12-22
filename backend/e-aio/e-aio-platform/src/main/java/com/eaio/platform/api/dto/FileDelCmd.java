package com.eaio.platform.api.dto;

import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.PositiveOrZero;

public record FileDelCmd(
        @NotNull Long fileId,
        @NotNull @PositiveOrZero Integer version) {

    public static FileDelCmd of(long fileId, int version) {
        return new FileDelCmd(fileId, version);
    }
}
