package com.eaio.iam.api.dto;

import java.util.List;

public record OrgDeregisterPreviewDTO(
        Long nodeId,
        int descendantCount,
        int userCount,
        int activeRoleGrantCount,
        int onlineSessionCount,
        int activeCrossOrgGrantCount,
        List<String> blockers) {
}
