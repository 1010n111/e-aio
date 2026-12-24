package com.eaio.mdm.api.dto;

import java.util.Map;

import jakarta.validation.constraints.NotBlank;

public record DuplicateDetectCmd(@NotBlank String typeCode, Long instanceId, String code, String name,
                                 Map<String, Object> attributes, boolean fuzzy) {
}
