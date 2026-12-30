package com.eaio.oa.api.dto;
import java.time.Instant;

public record DocPermissionDTO(Long id, String subjectType, Long subjectId, String subjectName,
                               String permission, Long grantedBy, Instant createdAt) {
}
