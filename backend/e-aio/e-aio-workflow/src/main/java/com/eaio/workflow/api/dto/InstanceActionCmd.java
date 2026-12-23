package com.eaio.workflow.api.dto;

import jakarta.validation.constraints.NotNull;

public record InstanceActionCmd(@NotNull Long instanceId, String reason) {
}
