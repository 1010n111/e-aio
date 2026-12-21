package com.eaio.iam.api.dto;

import java.util.List;

public record MenuNodeDTO(
        Long id,
        String code,
        String name,
        String routePath,
        String icon,
        int sortOrder,
        List<MenuNodeDTO> children) {
}
