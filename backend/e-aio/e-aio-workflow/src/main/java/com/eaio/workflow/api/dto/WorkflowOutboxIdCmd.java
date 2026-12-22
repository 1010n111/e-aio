package com.eaio.workflow.api.dto;

import jakarta.validation.constraints.NotNull;

public record WorkflowOutboxIdCmd(@NotNull Long id) {
}
