package com.eaio.platform.api.dto;

public record DictTypeQuery(
        String typeCode,
        String typeName,
        String status,
        Integer pageNum,
        Integer pageSize,
        String orderBy,
        String orderDir) {
}
