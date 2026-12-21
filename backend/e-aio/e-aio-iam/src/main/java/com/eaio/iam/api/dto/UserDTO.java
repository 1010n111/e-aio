package com.eaio.iam.api.dto;

import java.time.Instant;
import java.util.List;

public record UserDTO(
        Long id,
        String username,
        String nickname,
        String realName,
        String mobile,
        String email,
        String userType,
        String status,
        boolean mfaEnabled,
        boolean superAdmin,
        String source,
        Instant lastLoginAt,
        Instant lockedUntil,
        List<UserOrgDTO> orgs,
        List<RoleBriefDTO> roles) {
}
