package com.eaio.platform.api.dto;

import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Size;

public record JobDelCmd(
        @NotBlank @Size(max = 64) String jobCode,
        @NotNull Integer version) {
}
