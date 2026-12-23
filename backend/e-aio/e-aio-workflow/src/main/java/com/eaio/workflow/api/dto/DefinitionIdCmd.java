package com.eaio.workflow.api.dto;

import jakarta.validation.constraints.NotNull;

public record DefinitionIdCmd(@NotNull Long id) {
}
