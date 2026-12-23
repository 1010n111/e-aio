package com.eaio.mdm.api.dto;

import java.util.Map;

import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotNull;

public record MasterDataUpdateCmd(@NotNull Long instanceId, @NotNull Integer version, @NotBlank String name,
                                  Long categoryId, Map<String, Object> attributes, String reason) {
}
