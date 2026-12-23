package com.eaio.approval.api.dto;

import jakarta.validation.constraints.NotNull;

public record ApprovalRuleIdCmd(@NotNull Long ruleId) {
}
