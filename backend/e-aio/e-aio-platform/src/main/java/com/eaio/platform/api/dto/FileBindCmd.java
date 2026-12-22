package com.eaio.platform.api.dto;

import java.util.List;

import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotEmpty;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Positive;

public record FileBindCmd(
        @NotBlank String bizType,
        @NotNull @Positive Long bizId,
        @NotEmpty List<Long> fileIds) {
}
