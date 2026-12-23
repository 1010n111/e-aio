package com.eaio.approval.api.dto;

import jakarta.validation.constraints.NotNull;

public record ApprovalTransferCmd(@NotNull Long taskId, @NotNull Long targetUserId, String comment, Integer version) {
}
