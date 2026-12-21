package com.eaio.iam.api.dto;

public record TenantContext(
        long userId,
        String username,
        Long orgId,
        String orgPath,
        boolean superAdmin,
        String sessionId,
        int permissionsVersion) {
}
