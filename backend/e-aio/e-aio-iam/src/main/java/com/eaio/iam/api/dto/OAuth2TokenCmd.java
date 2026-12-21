package com.eaio.iam.api.dto;

public record OAuth2TokenCmd(
        String grantType,
        String code,
        String refreshToken,
        String username,
        String password,
        String clientId,
        String clientSecret,
        String redirectUri,
        String codeVerifier) {
}
