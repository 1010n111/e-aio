package com.eaio.iam.api.dto;

import jakarta.validation.constraints.NotBlank;

public record LdapLoginCmd(
        @NotBlank String username,
        @NotBlank String password,
        Long idpId) {
}
