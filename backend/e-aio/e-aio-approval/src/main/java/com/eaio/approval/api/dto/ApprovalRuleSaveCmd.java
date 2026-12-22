package com.eaio.approval.api.dto;

import java.time.Instant;
import java.util.Map;

import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotNull;

public record ApprovalRuleSaveCmd(
        Long id,
        @NotBlank String ruleCode,
        @NotBlank String name,
        @NotBlank String bizType,
        @NotNull Long orgId,
        Integer priority,
        Map<String, Object> conditionJson,
        @NotBlank String targetDefKey,
        Boolean enabled,
        String description,
        Instant effectiveFrom,
        Instant effectiveTo) {
}
