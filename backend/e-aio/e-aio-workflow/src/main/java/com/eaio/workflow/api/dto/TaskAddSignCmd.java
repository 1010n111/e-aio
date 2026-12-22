package com.eaio.workflow.api.dto;

import jakarta.validation.constraints.NotNull;

public record TaskAddSignCmd(@NotNull Long taskId, @NotNull Long userId, String comment, Integer version) {
}
