package com.eaio.platform.api.dto;

import java.time.Instant;

public record FileQuery(
        String originalName,
        String bizType,
        Long bizId,
        Long uploaderId,
        Long uploaderOrgId,
        String source,
        Instant createdFrom,
        Instant createdTo,
        Integer pageNum,
        Integer pageSize,
        String orderBy,
        String orderDir) {
}
