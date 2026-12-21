package com.eaio.audit.api.dto;

public record AuditAlertRuleDTO(
        Long id,
        String ruleCode,
        String ruleName,
        boolean enabled,
        int level,
        String scope,
        String matchExpr,
        Integer windowSeconds,
        Integer threshold,
        String notifyChannel,
        String notifyTarget,
        boolean builtin,
        String remark) {
}
