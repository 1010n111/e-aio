package com.eaio.iam.api.dto;

import jakarta.validation.constraints.NotNull;

public record UserOrgUnassignCmd(
        @NotNull Long userId,
        @NotNull Long orgId) {
}
