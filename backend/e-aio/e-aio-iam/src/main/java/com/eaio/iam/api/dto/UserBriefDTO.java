package com.eaio.iam.api.dto;

public record UserBriefDTO(
        Long id,
        String username,
        String nickname,
        String realName,
        String mobile) {
}
