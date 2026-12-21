package com.eaio.iam.api.dto;

import java.time.Instant;

public record OrgLifecycleDTO(
        Long nodeId,
        String fromState,
        String toState,
        Instant occurredAt,
        String reason,
        int affectedUserCount,
        Long handoverToOrgId) {
}
