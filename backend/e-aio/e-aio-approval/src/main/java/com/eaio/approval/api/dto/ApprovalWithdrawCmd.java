package com.eaio.approval.api.dto;

import jakarta.validation.constraints.NotNull;

public record ApprovalWithdrawCmd(@NotNull Long instanceId, String reason) {
}
