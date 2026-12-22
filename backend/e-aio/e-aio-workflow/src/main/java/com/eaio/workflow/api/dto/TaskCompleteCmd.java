package com.eaio.workflow.api.dto;

import java.util.List;
import java.util.Map;

import jakarta.validation.constraints.NotNull;

public record TaskCompleteCmd(
        @NotNull Long taskId,
        @NotNull TaskAction action,
        String comment,
        List<Long> attachmentIds,
        Map<String, Object> formData,
        Map<String, Object> variables,
        Integer version) {
}
