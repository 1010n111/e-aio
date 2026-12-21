package com.eaio.iam.api.dto;

import jakarta.validation.constraints.NotNull;

public record UserOrgCmd(
        @NotNull Long orgId,
        Boolean primaryOrg,
        Long positionId) {
}
