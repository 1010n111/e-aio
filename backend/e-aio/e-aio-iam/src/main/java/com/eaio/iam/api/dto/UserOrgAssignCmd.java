package com.eaio.iam.api.dto;

import jakarta.validation.constraints.NotNull;

public record UserOrgAssignCmd(
        @NotNull Long userId,
        @NotNull Long orgId,
        Boolean primaryOrg,
        Long positionId) {
}
