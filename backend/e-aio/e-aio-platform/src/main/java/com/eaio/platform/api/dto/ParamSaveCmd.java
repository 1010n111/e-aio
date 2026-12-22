package com.eaio.platform.api.dto;

import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.Size;

public record ParamSaveCmd(
        @NotBlank @Size(max = 128) String paramKey,
        @NotBlank String paramLevel,
        long ownerId,
        String paramValue,
        @NotBlank String valueType,
        @Size(max = 64) String paramGroup,
        @Size(max = 255) String remark,
        Integer version) {
}
