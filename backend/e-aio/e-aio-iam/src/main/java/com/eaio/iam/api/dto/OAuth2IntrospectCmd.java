package com.eaio.iam.api.dto;

public record OAuth2IntrospectCmd(
        String token,
        String tokenTypeHint,
        String clientId,
        String clientSecret) {
}
