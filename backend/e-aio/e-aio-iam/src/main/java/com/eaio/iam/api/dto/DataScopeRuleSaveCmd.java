package com.eaio.iam.api.dto;

import java.time.Instant;
import java.util.List;

public record DataScopeRuleSaveCmd(
        Long id,
        String subjectType,
        Long subjectId,
        String resourceCode,
        String scopeType,
        List<Long> customOrgIds,
        String effect,
        Integer priority,
        Instant validFrom,
        Instant validTo) {
}
