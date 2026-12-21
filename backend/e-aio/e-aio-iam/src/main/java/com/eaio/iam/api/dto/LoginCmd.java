package com.eaio.iam.api.dto;

import jakarta.validation.constraints.NotBlank;

public record LoginCmd(
        @NotBlank String username,
        @NotBlank String password,
        String captchaId,
        String captcha,
        Long orgId,
        String device) {
}
