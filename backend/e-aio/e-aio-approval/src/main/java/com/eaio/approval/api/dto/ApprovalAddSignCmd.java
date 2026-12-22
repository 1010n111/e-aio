package com.eaio.approval.api.dto;

import jakarta.validation.constraints.NotNull;

public record ApprovalAddSignCmd(@NotNull Long taskId, @NotNull Long userId, String comment, Integer version) {
}
