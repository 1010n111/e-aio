package com.eaio.platform.api.dto;

import jakarta.validation.constraints.NotBlank;

public record ParamGetCmd(
        @NotBlank String paramKey,
        String paramLevel,
        Long ownerId) {
}
