package com.eaio.approval.api.dto;

import java.util.List;
import java.util.Map;

import jakarta.validation.constraints.NotNull;

public record ApprovalActionCmd(
        @NotNull Long taskId,
        String comment,
        List<Long> attachmentIds,
        Map<String, Object> formData,
        Map<String, Object> variables,
        Integer version) {
}
