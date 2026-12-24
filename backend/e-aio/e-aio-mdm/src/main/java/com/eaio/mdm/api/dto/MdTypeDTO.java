package com.eaio.mdm.api.dto;

import java.time.Instant;
import java.util.List;

import com.eaio.mdm.api.MaintainScope;

public record MdTypeDTO(Long id, String code, String name, String description, MaintainScope maintainScope,
                        boolean approvalRequired, boolean dedupEnabled, List<String> dedupKeys,
                        boolean codeRuleEnabled, String status, int version, Instant updatedAt) {
}
