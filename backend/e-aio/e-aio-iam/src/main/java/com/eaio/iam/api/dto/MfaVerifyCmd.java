package com.eaio.iam.api.dto;

import jakarta.validation.constraints.NotBlank;

public record MfaVerifyCmd(
        @NotBlank String mfaChallengeId,
        @NotBlank String totpCode,
        String device) {
}
