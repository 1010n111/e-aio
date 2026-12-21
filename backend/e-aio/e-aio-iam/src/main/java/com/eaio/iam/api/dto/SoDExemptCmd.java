package com.eaio.iam.api.dto;

import java.time.Instant;

public record SoDExemptCmd(
        Long id,
        Long ruleId,
        Long userId,
        String reason,
        Long approvedBy,
        Instant validFrom,
        Instant validTo,
        String status) {
}
