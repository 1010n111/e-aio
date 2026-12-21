package com.eaio.iam.api.dto;

import java.time.Instant;
import java.util.List;
import jakarta.validation.constraints.NotNull;

public record UserRoleAssignCmd(
        @NotNull Long userId,
        List<Long> roleIds,
        Long orgScopeId,
        Instant startAt,
        Instant endAt) {
}
