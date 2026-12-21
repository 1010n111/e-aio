package com.eaio.iam.api.dto;

import java.util.List;

public record AbacTestResult(
        boolean allowed,
        String matchedPolicyCode,
        String effect,
        List<String> reasons) {
}
