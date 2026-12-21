package com.eaio.iam.api.dto;

public record OrgNodeDTO(
        Long id,
        String code,
        String name,
        String shortName,
        String nodeType,
        Long parentId,
        String path,
        int level,
        String lifecycle,
        Long managerUserId,
        int sortOrder) {
}
