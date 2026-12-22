package com.eaio.platform.api.dto;

public record DictTypeDTO(
        long id,
        String typeCode,
        String typeName,
        String status,
        boolean builtin,
        int itemCount,
        String remark,
        int version) {
}
