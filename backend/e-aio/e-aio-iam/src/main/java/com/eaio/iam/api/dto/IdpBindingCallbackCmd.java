package com.eaio.iam.api.dto;

import jakarta.validation.constraints.NotBlank;

public record IdpBindingCallbackCmd(
        @NotBlank String code,
        @NotBlank String state) {
}
