package com.eaio.mdm.api.dto;

import java.util.Map;

import com.eaio.mdm.api.MdAttrDataType;

public record MdAttributeDTO(Long id, String typeCode, String attrCode, String name, MdAttrDataType dataType,
                             boolean required, boolean uniqueFlag, boolean editable, String defaultValue,
                             Map<String, Object> validation, String unit, boolean sensitive, boolean indexed,
                             int sortOrder, String status, int version) {
}
