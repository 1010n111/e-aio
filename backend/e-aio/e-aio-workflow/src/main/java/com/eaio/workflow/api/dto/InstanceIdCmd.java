package com.eaio.workflow.api.dto;

import jakarta.validation.constraints.NotNull;

public record InstanceIdCmd(@NotNull Long instanceId) {
}
