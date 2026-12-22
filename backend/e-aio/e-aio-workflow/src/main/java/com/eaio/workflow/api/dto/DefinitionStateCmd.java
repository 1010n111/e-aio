package com.eaio.workflow.api.dto;

import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotNull;

public record DefinitionStateCmd(
        @NotNull Long id,
        @NotBlank String action) {
}
