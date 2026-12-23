package com.eaio.mdm.api.dto;

import jakarta.validation.constraints.NotBlank;

public record MdCategorySaveCmd(Long id, @NotBlank String typeCode, Long parentId,
                                @NotBlank String code, @NotBlank String name, int sortOrder) {
}
