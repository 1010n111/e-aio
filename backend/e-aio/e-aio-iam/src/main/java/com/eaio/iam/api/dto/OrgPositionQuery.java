package com.eaio.iam.api.dto;

public record OrgPositionQuery(
        Long orgId,
        Long positionId,
        String status) {
}
