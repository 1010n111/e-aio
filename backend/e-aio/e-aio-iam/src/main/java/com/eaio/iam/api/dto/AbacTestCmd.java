package com.eaio.iam.api.dto;

import java.util.Map;

public record AbacTestCmd(
        Long policyId,
        Long userId,
        String resourceCode,
        String action,
        Map<String, Object> subjectAttrs,
        Map<String, Object> resourceAttrs,
        Map<String, Object> envAttrs) {
}
