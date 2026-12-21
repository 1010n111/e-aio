package com.eaio.iam.api.dto;

import jakarta.validation.constraints.NotNull;

public record OrgMoveCmd(
        @NotNull Long nodeId,
        @NotNull Long newParentId,
        Integer sortOrder) {
}
