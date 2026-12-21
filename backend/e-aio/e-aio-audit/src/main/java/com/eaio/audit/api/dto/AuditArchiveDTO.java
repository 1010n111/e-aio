package com.eaio.audit.api.dto;

import java.time.Instant;

public record AuditArchiveDTO(
        long id,
        String chainKey,
        Instant fromTime,
        Instant toTime,
        Long fromSeq,
        Long toSeq,
        long rowCount,
        String objectKey,
        Long fileId,
        String checksum,
        String compression,
        String status,
        String failReason,
        Long rootId,
        Instant createdAt) {
}
