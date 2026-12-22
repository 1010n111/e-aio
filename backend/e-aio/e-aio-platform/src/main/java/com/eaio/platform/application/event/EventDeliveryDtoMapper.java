package com.eaio.platform.application.event;

import com.eaio.platform.api.dto.EventDeliveryDTO;
import com.eaio.platform.domain.event.EventDelivery;
import org.springframework.stereotype.Component;

@Component
public class EventDeliveryDtoMapper {

    static final int PREVIEW_MAX = 1000;

    public EventDeliveryDTO toDto(EventDelivery row) {
        return new EventDeliveryDTO(
                row.getEventId(),
                row.getEventType(),
                row.getStatus(),
                row.getAttemptCount() == null ? 0 : row.getAttemptCount(),
                row.getMaxAttempt() == null ? 0 : row.getMaxAttempt(),
                row.getNextRetryTime(),
                row.getLastError(),
                row.getTraceId(),
                row.getCreatedAt(),
                row.getFinishTime(),
                preview(row.getPayloadJson()));
    }

    static String preview(String payloadJson) {
        if (payloadJson == null || payloadJson.isEmpty()) {
            return payloadJson;
        }
        return payloadJson.length() <= PREVIEW_MAX ? payloadJson : payloadJson.substring(0, PREVIEW_MAX);
    }
}
