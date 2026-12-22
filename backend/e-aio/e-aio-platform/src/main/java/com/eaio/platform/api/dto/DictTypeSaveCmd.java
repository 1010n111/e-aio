package com.eaio.platform.api.dto;

import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.Size;

public record DictTypeSaveCmd(
        @NotBlank @Size(max = 64) String typeCode,
        @NotBlank @Size(max = 128) String typeName,
        @Size(max = 32) String status,
        @Size(max = 255) String remark,
        Integer version) {
}
