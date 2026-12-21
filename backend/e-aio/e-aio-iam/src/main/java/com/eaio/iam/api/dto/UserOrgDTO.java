package com.eaio.iam.api.dto;

public record UserOrgDTO(
        Long orgId,
        String orgName,
        Boolean primaryOrg,
        String status) {
}
