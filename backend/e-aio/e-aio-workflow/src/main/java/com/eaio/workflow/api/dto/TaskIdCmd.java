package com.eaio.workflow.api.dto;

import jakarta.validation.constraints.NotNull;

public record TaskIdCmd(@NotNull Long taskId) {
}
