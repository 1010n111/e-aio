package com.eaio.platform.api.dto;

import java.time.Instant;

public record FileDTO(
        long id,
        String originalName,
        String extension,
        String contentType,
        long sizeBytes,
        String sha256,
        String storageType,
        Long uploaderId,
        long uploaderOrgId,
        String source,
        Instant createdAt,
        int version,
        String url) {
}
