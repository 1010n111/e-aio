package com.eaio.iam.api.dto;

import jakarta.validation.constraints.NotNull;

public record IdpSsoIdCmd(
        @NotNull Long id) {
}
