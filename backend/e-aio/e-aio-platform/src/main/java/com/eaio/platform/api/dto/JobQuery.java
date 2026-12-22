package com.eaio.platform.api.dto;

public record JobQuery(
        String jobCode,
        Boolean enabled,
        Integer pageNum,
        Integer pageSize,
        String orderBy,
        String orderDir) {
}
