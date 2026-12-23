package com.eaio.mdm.api.dto;

import java.util.Map;

import com.eaio.mdm.api.MdVisibility;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotNull;

public record MasterDataCreateCmd(@NotBlank String typeCode, String code, @NotBlank String name, Long categoryId,
                                  @NotNull MdVisibility visibility, Map<String, Object> attributes, String reason) {
}
