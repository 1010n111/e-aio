package com.eaio.platform.api.dto;

import java.time.Instant;

public record ParamDTO(
        long id,
        String paramKey,
        String paramLevel,
        long ownerId,
        String paramValue,
        String valueType,
        String paramGroup,
        boolean encrypted,
        boolean builtin,
        boolean hotReload,
        int version,
        Instant updatedAt) {
}
