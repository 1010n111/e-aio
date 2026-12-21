package com.eaio.iam.api.dto;

import java.util.List;

public record MfaEnrollDTO(
        String secret,
        String otpauthUri,
        List<String> recoveryCodes) {
}
