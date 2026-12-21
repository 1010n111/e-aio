package com.eaio.iam.api.dto;

public record PositionDTO(
        Long id,
        String code,
        String name,
        Short positionLevel,
        Integer headcountLimit,
        String status) {
}
