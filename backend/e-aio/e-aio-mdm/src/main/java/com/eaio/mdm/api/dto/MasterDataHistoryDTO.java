package com.eaio.mdm.api.dto;

import java.time.Instant;
import java.util.Map;

public record MasterDataHistoryDTO(Long id, Long instanceId, String changeType, Map<String, Object> before,
                                   Map<String, Object> after, Long operatorId, String reason, Instant createdAt) {
}
