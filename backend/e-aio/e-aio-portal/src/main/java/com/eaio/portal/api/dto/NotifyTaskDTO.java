package com.eaio.portal.api.dto;

import java.time.Instant;

public record NotifyTaskDTO(Long id, String channel, String templateCode, String title,
                            Long receiverUserId, String receiverAddressMasked, String status,
                            int attempts, int maxAttempts, Instant nextRetryAt, Instant sentAt,
                            String lastError, Instant createdAt) {
}
