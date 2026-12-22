package com.eaio.platform.api.dto;

import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.Size;

public record DictItemSaveCmd(
        @NotBlank @Size(max = 64) String typeCode,
        @NotBlank @Size(max = 128) String itemValue,
        @NotBlank @Size(max = 128) String itemLabel,
        Integer sortNo,
        @Size(max = 32) String status,
        Boolean isDefault,
        @Size(max = 2000) String extJson,
        Integer version) {
}
