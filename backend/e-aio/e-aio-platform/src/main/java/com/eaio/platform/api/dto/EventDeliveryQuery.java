package com.eaio.platform.api.dto;

import java.time.Instant;

public record EventDeliveryQuery(
        String eventId,
        String eventType,
        String status,
        Instant createdFrom,
        Instant createdTo,
        Integer pageNum,
        Integer pageSize,
        String orderBy,
        String orderDir) {
}
