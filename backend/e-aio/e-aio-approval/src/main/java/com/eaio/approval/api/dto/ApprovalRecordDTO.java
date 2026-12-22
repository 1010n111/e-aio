package com.eaio.approval.api.dto;

import java.time.Instant;
import java.util.List;
import java.util.Map;

public record ApprovalRecordDTO(
        Long id,
        Long instanceId,
        Long taskId,
        String nodeKey,
        String nodeName,
        String action,
        Long operatorId,
        String comment,
        List<Long> attachmentIds,
        Map<String, Object> formSnapshot,
        Map<String, Object> detail,
        Instant createdAt) {
}
