package com.eaio.iam.api.dto;

import java.util.List;
import jakarta.validation.constraints.NotNull;

public record SoDCheckCmd(
        @NotNull Long userId,
        List<String> permissionCodes) {
}
