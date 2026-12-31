package com.eaio.iam.api.dto;

public record SsoProviderDTO(
        String code,
        String name,
        String protocol,
        String domain) {
}
