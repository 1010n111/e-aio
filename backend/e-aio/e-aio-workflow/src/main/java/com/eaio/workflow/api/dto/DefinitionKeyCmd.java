package com.eaio.workflow.api.dto;

import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.Size;

public record DefinitionKeyCmd(@NotBlank @Size(max = 64) String defKey) {
}
