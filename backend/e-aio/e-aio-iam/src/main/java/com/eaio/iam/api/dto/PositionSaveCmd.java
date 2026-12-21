package com.eaio.iam.api.dto;

import jakarta.validation.constraints.NotBlank;

public record PositionSaveCmd(
        Long id,
        @NotBlank String code,
        @NotBlank String name,
        Short positionLevel,
        Integer headcountLimit,
        String status) {
}
