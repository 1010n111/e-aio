package com.eaio.platform.api.dto;

public record ParamQuery(
        String paramKey,
        String paramLevel,
        Long ownerId,
        String paramGroup,
        Integer pageNum,
        Integer pageSize,
        String orderBy,
        String orderDir) {
}
