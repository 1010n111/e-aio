package com.eaio.workflow.api.dto;

public record TaskCompleteResult(
        Long instanceId,
        Long taskId,
        boolean instanceEnded,
        String instanceStatus,
        String result) {
}
