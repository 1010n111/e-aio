package com.eaio.iam.api.dto;

public record ContactDTO(
        Long userId,
        String username,
        String realName,
        String nickname,
        String mobile,
        String email,
        Long orgId,
        String orgName,
        String positionName,
        String workPhone) {
}
