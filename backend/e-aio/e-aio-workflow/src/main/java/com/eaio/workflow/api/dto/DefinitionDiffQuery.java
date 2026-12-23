package com.eaio.workflow.api.dto;

import jakarta.validation.constraints.NotNull;

public record DefinitionDiffQuery(
        @NotNull Long fromId,
        @NotNull Long toId) {
}
