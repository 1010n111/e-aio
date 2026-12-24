package com.eaio.mdm.api.dto;

import java.time.Instant;
import java.util.Map;

import com.eaio.mdm.api.MdInstanceStatus;
import com.eaio.mdm.api.MdVisibility;

public record MasterDataDTO(Long id, String typeCode, String code, String name, Long categoryId, Long orgId,
                            MdVisibility visibility, MdInstanceStatus status, Map<String, Object> attributes,
                            int version, Instant effectiveAt, Instant updatedAt, Long mergedIntoId) {
}
