package com.eaio.workflow.api.dto;

import java.util.Map;

import jakarta.validation.constraints.NotNull;

public record FormValidateCmd(@NotNull Long templateId, Map<String, Object> data) {
}
