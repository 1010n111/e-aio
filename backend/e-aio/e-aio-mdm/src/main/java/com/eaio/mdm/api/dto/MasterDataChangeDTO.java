package com.eaio.mdm.api.dto;

import java.time.Instant;
import java.util.Map;

import com.eaio.mdm.api.MdChangeStatus;
import com.eaio.mdm.api.MdChangeType;

public record MasterDataChangeDTO(Long id, Long instanceId, String typeCode, MdChangeType changeType,
                                  MdChangeStatus status, String reason, Long approvalInstanceId, Long applicantId,
                                  Long orgId, Instant appliedAt, Integer version, Instant createdAt,
                                  Map<String, Object> before, Map<String, Object> after) {
}
