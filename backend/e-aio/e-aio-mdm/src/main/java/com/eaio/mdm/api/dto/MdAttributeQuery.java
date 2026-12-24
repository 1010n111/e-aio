package com.eaio.mdm.api.dto;

import jakarta.validation.constraints.NotBlank;

public record MdAttributeQuery(@NotBlank String typeCode, int pageNum, int pageSize) {
}
