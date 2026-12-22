package com.eaio.approval.api.dto;

import jakarta.validation.constraints.NotNull;

public record ApprovalInstanceIdCmd(@NotNull Long instanceId) {
}
