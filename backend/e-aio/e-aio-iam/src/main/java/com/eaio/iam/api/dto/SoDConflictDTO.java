package com.eaio.iam.api.dto;

public record SoDConflictDTO(
        String ruleCode,
        String ruleName,
        String permissionA,
        String permissionB,
        String severity) {
}
