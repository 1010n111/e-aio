package com.eaio.mdm.api.dto;

import jakarta.validation.constraints.NotBlank;

public record MdAttributeDelCmd(@NotBlank String typeCode, @NotBlank String attrCode) {
}
