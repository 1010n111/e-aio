package com.eaio.iam.api.dto;

import java.util.List;
import jakarta.validation.constraints.NotNull;

public record UserRoleRevokeCmd(
        @NotNull Long userId,
        List<Long> roleIds,
        Long orgScopeId) {
}
