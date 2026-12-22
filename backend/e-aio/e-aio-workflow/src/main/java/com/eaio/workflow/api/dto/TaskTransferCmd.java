package com.eaio.workflow.api.dto;

import jakarta.validation.constraints.NotNull;

public record TaskTransferCmd(@NotNull Long taskId, @NotNull Long targetUserId, String comment, Integer version) {
}
