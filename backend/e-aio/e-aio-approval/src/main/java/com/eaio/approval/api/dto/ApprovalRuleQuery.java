package com.eaio.approval.api.dto;

public record ApprovalRuleQuery(
        String bizType,
        String keyword,
        Boolean enabled,
        Long orgId,
        int pageNum,
        int pageSize) {
}
