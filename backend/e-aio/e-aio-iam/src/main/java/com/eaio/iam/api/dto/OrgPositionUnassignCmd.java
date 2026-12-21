package com.eaio.iam.api.dto;

import jakarta.validation.constraints.NotNull;

public record OrgPositionUnassignCmd(
        @NotNull Long orgId,
        @NotNull Long positionId) {
}
