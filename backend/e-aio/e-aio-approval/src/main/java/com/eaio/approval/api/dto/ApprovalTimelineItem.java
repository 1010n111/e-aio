package com.eaio.approval.api.dto;

import java.time.Instant;
import java.util.List;
import java.util.Map;

public record ApprovalTimelineItem(
        int seq,
        String nodeKey,
        String nodeName,
        String action,
        Long operatorId,
        String operatorName,
        String comment,
        List<Long> attachmentIds,
        Map<String, Object> formSnapshot,
        Instant occurredAt,
        String origin) {
}
