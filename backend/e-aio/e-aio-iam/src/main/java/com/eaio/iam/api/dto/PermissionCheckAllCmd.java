package com.eaio.iam.api.dto;

import java.util.List;
import jakarta.validation.constraints.NotNull;

public record PermissionCheckAllCmd(
        @NotNull List<String> codes) {
}
