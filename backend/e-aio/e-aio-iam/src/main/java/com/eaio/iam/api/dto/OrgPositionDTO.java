package com.eaio.iam.api.dto;

public record OrgPositionDTO(
        Long id,
        Long orgId,
        Long positionId,
        Integer headcount,
        String status) {
}
