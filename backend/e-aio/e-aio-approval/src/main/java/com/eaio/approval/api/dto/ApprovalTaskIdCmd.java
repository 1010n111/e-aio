package com.eaio.approval.api.dto;

import jakarta.validation.constraints.NotNull;

public record ApprovalTaskIdCmd(@NotNull Long taskId) {
}
