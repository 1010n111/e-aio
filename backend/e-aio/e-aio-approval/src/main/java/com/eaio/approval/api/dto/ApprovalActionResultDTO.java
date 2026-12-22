package com.eaio.approval.api.dto;

public record ApprovalActionResultDTO(
        Long instanceId,
        Long taskId,
        boolean instanceEnded,
        String instanceStatus,
        String result) {
}
