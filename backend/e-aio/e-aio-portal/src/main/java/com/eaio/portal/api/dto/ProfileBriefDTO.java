package com.eaio.portal.api.dto;

import java.time.Instant;

public record ProfileBriefDTO(Long userId, String username, String nickname, String email, String mobile,
                              Long orgId, String orgName, Instant lastLoginAt) {
}
