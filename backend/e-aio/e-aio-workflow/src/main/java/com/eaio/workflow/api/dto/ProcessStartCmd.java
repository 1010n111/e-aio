package com.eaio.workflow.api.dto;

import java.util.Map;

import jakarta.validation.constraints.NotBlank;

public record ProcessStartCmd(
        @NotBlank String defKey,
        Integer defVersion,
        @NotBlank String bizType,
        @NotBlank String bizId,
        @NotBlank String title,
        Map<String, Object> summary,
        String bizUrl,
        ProcessSource source,
        Map<String, Object> variables,
        Map<String, Object> formData) {
}
