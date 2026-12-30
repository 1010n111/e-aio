package com.eaio.oa.api.dto;
import java.time.Instant;

public record ConversationDTO(Long id, String type, String name, Long ownerId,
                              String displayName, String lastMessage, Instant lastMessageAt,
                              int unreadCount) {
}
