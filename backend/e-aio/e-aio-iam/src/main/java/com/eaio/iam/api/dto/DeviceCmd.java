package com.eaio.iam.api.dto;

import jakarta.validation.constraints.NotBlank;

public record DeviceCmd(
        @NotBlank String device) {
}
