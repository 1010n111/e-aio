package com.eaio.platform.api.dto;

import java.util.List;

public record ParamWithSourceDTO(
        String paramKey,
        String effectiveValue,
        String source,
        String sourceLevel,
        List<ParamDTO> candidates,
        boolean hotReload) {
}
