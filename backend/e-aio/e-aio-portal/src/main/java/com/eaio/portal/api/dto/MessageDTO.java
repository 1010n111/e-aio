package com.eaio.portal.api.dto;

import java.time.Instant;

public record MessageDTO(Long id, String category, String title, String content, String link,
                        String priority, Long senderId, String senderName, String bizType, Long bizId,
                        Instant publishedAt, boolean read, Instant readAt, boolean mentioned) {
}
