package com.eaio.iam.api.dto;

import jakarta.validation.constraints.NotNull;

public record IdpLdapSyncCmd(
        @NotNull Long id) {
}
