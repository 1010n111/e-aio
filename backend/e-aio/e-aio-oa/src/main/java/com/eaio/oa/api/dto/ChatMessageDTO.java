package com.eaio.oa.api.dto;
import java.time.Instant;

public record ChatMessageDTO(Long id, Long conversationId, Long senderId, String senderName,
                             String content, String contentType, Instant createdAt) {
}
