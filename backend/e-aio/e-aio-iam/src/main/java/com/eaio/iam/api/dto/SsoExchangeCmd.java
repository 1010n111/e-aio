package com.eaio.iam.api.dto;

import jakarta.validation.constraints.NotBlank;

public record SsoExchangeCmd(@NotBlank String ssoCode) {
}
