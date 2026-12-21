package com.eaio.iam.api.dto;

import jakarta.validation.constraints.Max;
import jakarta.validation.constraints.Min;

public record OrgTreeQuery(
        Long rootId,
        @Min(1) @Max(6) int depth) {
}
