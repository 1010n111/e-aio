package com.eaio.iam.api.dto;

import java.util.List;
import jakarta.validation.constraints.NotNull;

public record RolePermissionsCmd(
        @NotNull Long roleId,
        List<Long> permissionIds) {
}
