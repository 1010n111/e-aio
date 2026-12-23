package com.eaio.approval.api.dto;

import java.math.BigDecimal;
import java.util.Map;

import jakarta.validation.constraints.NotBlank;

public record ApprovalSubmitCmd(
        @NotBlank String bizType,
        @NotBlank String bizId,
        @NotBlank String title,
        Map<String, Object> summary,
        String bizUrl,
        BigDecimal amount,
        Integer applicantLevel,
        Map<String, Object> variables,
        Map<String, Object> formData) {
}
