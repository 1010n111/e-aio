package com.eaio.platform.api.dto;

public record DictItemQuery(
        String typeCode,
        String itemValue,
        String status,
        Integer pageNum,
        Integer pageSize,
        String orderBy,
        String orderDir) {
}
