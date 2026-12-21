package com.eaio.iam.api.dto;

import jakarta.validation.constraints.NotNull;

public record SessionRevokeCmd(
        @NotNull Long sessionId,
        String reason) {
}
