package com.eaio.iam.api.dto;

import java.time.Instant;
import java.util.List;
import jakarta.validation.constraints.NotNull;

public record RoleAssignCmd(
        @NotNull Long roleId,
        List<Long> userIds,
        Long orgScopeId,
        Instant startAt,
        Instant endAt) {
}
