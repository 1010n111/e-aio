package com.eaio.workflow.api.dto;

import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotNull;

public record FormDataQuery(@NotNull Long instanceId, @NotBlank String nodeKey) {
}
