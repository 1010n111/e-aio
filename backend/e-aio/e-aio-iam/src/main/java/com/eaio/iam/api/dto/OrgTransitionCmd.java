package com.eaio.iam.api.dto;

import jakarta.validation.constraints.NotBlank;

public record OrgTransitionCmd(
        @NotBlank String targetState,
        String reason) {
}
