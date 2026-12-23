package com.eaio.mdm.api.dto;

import java.time.Instant;
import java.util.Map;

import com.eaio.mdm.api.MdOperation;

public record MdChangeFeedItemDTO(Long feedId, String eventId, String typeCode, Long instanceId, String code,
        MdOperation operation, Long orgId, Map<String, Object> payload, Instant occurredAt) {
}
