package com.eaio.platform.api.dto;

import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.Size;

public record JobCodeCmd(@NotBlank @Size(max = 64) String jobCode) {
}
