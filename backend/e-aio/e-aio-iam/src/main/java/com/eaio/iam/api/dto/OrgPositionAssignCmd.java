package com.eaio.iam.api.dto;

import jakarta.validation.constraints.NotNull;

public record OrgPositionAssignCmd(
        @NotNull Long orgId,
        @NotNull Long positionId,
        Integer headcount,
        String status) {
}
