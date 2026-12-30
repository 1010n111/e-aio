package com.eaio.oa.api.dto;
import java.time.Instant;
import java.util.List;

public record DocDTO(Long id, String name, Long ownerId, String ownerName, Long fileId,
                     Long currentVersionId, Integer currentVersionNo, String visibility,
                     String summary, List<String> tags, String status, Instant updatedAt,
                     List<DocPermissionDTO> permissions) {
}
