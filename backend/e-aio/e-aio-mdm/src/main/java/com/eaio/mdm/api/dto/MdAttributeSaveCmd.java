package com.eaio.mdm.api.dto;

import java.util.Map;

import com.eaio.mdm.api.MdAttrDataType;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Pattern;

public record MdAttributeSaveCmd(Long id, @NotBlank String typeCode,
                                 @NotBlank @Pattern(regexp = "^[a-z][a-z0-9_]{1,47}$") String attrCode,
                                 @NotBlank String name, @NotNull MdAttrDataType dataType, boolean required,
                                 boolean uniqueFlag, boolean editable, String defaultValue,
                                 Map<String, Object> validation, String unit, boolean sensitive, boolean indexed,
                                 int sortOrder) {
}
