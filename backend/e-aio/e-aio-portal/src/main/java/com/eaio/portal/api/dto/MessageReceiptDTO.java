package com.eaio.portal.api.dto;

import java.time.Instant;

public record MessageReceiptDTO(Long userId, String userName, boolean read, Instant readAt,
                                boolean mentioned) {
}
