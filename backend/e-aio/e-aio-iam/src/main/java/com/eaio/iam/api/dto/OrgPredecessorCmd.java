package com.eaio.iam.api.dto;

import jakarta.validation.constraints.NotNull;

public record OrgPredecessorCmd(
        @NotNull Long nodeId) {
}
