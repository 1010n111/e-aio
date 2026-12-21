package com.eaio.iam.api.dto;

import java.time.Instant;

public record AuthSessionDTO(
        Long id,
        Long userId,
        String username,
        Long orgId,
        String ip,
        String device,
        String status,
        Instant createdAt,
        Instant lastActiveAt,
        Instant expiresAt,
        Instant revokedAt) {
}
