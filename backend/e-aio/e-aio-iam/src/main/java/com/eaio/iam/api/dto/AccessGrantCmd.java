package com.eaio.iam.api.dto;

import java.time.Instant;
import java.util.List;

public record AccessGrantCmd(
        String grantType,
        long granteeUserId,
        String resourceCode,
        String businessId,
        List<Long> orgIds,
        Instant validFrom,
        Instant validTo) {
}
