package com.eaio.iam.api.dto;

public record OAuth2AuthorizeQuery(
        String responseType,
        String clientId,
        String redirectUri,
        String scope,
        String state,
        String codeChallenge,
        String codeChallengeMethod) {
}
