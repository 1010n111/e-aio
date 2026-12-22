package com.eaio.platform.api.dto;

import jakarta.validation.constraints.NotNull;

public record JobRunIdCmd(@NotNull Long runId) {
}
