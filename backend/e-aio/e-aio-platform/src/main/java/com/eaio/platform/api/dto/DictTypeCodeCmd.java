package com.eaio.platform.api.dto;

import jakarta.validation.constraints.NotBlank;

public record DictTypeCodeCmd(@NotBlank String typeCode) {
}
