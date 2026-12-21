package com.eaio.iam.api.dto;

public record TokenDTO(
        String accessToken,
        String refreshToken,
        String tokenType,
        long expiresIn,
        Long orgId,
        boolean mfaRequired,
        String mfaChallengeId) {
}
