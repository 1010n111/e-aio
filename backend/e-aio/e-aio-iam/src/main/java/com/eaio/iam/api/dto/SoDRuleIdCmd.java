package com.eaio.iam.api.dto;

import jakarta.validation.constraints.NotNull;

public record SoDRuleIdCmd(
        @NotNull Long ruleId) {
}
