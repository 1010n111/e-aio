package com.eaio.oa.api.dto;
import java.time.Instant;

public record DocVersionDTO(Long id, Long docId, int versionNo, Long fileId, long size,
                            String checksum, String comment, Long uploadedBy, String uploaderName,
                            Instant createdAt) {
}
