package com.eaio.iam.api.dto;

import jakarta.validation.constraints.NotNull;

public record IdpLdapTestCmd(
        @NotNull Long id) {
}
