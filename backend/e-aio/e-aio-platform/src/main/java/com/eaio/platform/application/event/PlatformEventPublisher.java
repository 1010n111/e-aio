package com.eaio.platform.application.event;

import java.time.Instant;

import com.eaio.common.exception.SystemException;
import com.eaio.common.id.IdGenerator;
import com.eaio.common.json.JsonUtils;
import com.eaio.platform.domain.event.EventDelivery;
import com.eaio.platform.domain.event.EventDeliveryStatus;
import com.eaio.platform.events.EventTypes;
import com.eaio.platform.events.PlatformEvent;
import com.eaio.platform.infrastructure.persistence.EventDeliveryStore;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.slf4j.MDC;
import org.springframework.context.ApplicationEventPublisher;
import org.springframework.stereotype.Component;
import org.springframework.transaction.annotation.Transactional;

@Component
public class PlatformEventPublisher {

    private static final Logger log = LoggerFactory.getLogger(PlatformEventPublisher.class);

    private final EventDeliveryStore deliveries;
    private final ApplicationEventPublisher events;
    private final EventParams params;
    private final IdGenerator idGenerator;

    public PlatformEventPublisher(EventDeliveryStore deliveries, ApplicationEventPublisher events,
            EventParams params, IdGenerator idGenerator) {
        this.deliveries = deliveries;
        this.events = events;
        this.params = params;
        this.idGenerator = idGenerator;
    }

    @Transactional
    public void publish(PlatformEvent event) {
        String eventType = event.getClass().getName();
        if (EventTypes.resolve(eventType).isEmpty()) {
            throw new SystemException("事件类型未在 com.eaio.platform.events.EventTypes 登记：" + eventType
                    + "（登记后才能进发件箱；未登记的类型重投时无法反序列化）");
        }
        EventDelivery row = new EventDelivery();
        row.setId(idGenerator.nextId());
        row.setEventId(event.eventId());
        row.setEventType(eventType);
        row.setPayloadJson(JsonUtils.toJson(event));
        row.setStatus(EventDeliveryStatus.RETRYING.name());
        row.setAttemptCount(1);
        row.setMaxAttempt(params.retryMax());
        row.setTraceId(MDC.get("traceId"));
        row.setCreatedAt(Instant.now());
        row.setVersion(0);
        deliveries.insert(row);
        events.publishEvent(new DeliveryRegistration(event));
        log.info("事件已登记待投递：eventType={} eventId={} maxAttempt={}", row.getEventType(), row.getEventId(),
                row.getMaxAttempt());
    }
}
