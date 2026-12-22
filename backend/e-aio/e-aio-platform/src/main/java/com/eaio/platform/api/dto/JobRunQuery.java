package com.eaio.platform.api.dto;

import java.time.Instant;

public record JobRunQuery(
        String jobCode,
        String status,
        Instant startFrom,
        Instant startTo,
        Integer pageNum,
        Integer pageSize,
        String orderBy,
        String orderDir) {
}
