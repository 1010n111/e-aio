package com.eaio.oa.api.dto;
import java.time.Instant;

public record TodoDTO(Long id, String sourceType, String sourceId, String title, String content,
                      String link, String bizType, Long bizId, String priority, Instant dueAt,
                      String status, Instant completedAt, boolean approvalTruncated) {
}
