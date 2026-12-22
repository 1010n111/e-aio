package com.eaio.approval.api.dto;

import java.time.Instant;
import java.util.Map;

public record ApprovalRuleDTO(
        Long id,
        String ruleCode,
        String name,
        String bizType,
        Long orgId,
        Integer priority,
        Map<String, Object> conditionJson,
        String targetDefKey,
        Boolean enabled,
        String description,
        Instant effectiveFrom,
        Instant effectiveTo,
        Integer version) {
}
