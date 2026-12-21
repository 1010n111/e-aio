package com.eaio.iam.api.dto;

import java.util.Map;

public record AbacPolicySaveCmd(
        Long id,
        String code,
        String name,
        String effect,
        String resourceCode,
        String action,
        Integer priority,
        Boolean enabled,
        String conditionJson,
        String conditionExpression,
        Map<String, Object> attrs) {
}
