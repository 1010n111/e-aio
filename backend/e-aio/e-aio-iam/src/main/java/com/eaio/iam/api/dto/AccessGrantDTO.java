package com.eaio.iam.api.dto;

import java.time.Instant;
import java.util.List;

public record AccessGrantDTO(
        Long id,
        Long granteeUserId,
        String grantType,
        String resourceCode,
        String businessId,
        List<Long> orgIds,
        Instant validFrom,
        Instant validTo,
        Long grantedBy,
        String status) {
}
