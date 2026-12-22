package com.eaio.platform.application.event;

import java.time.Instant;

import com.eaio.common.id.IdGenerator;
import com.eaio.platform.domain.event.EventDelivery;
import com.eaio.platform.domain.job.JobRetryPolicy;
import com.eaio.platform.events.EventDeadLetteredEvent;
import com.eaio.platform.events.InternalFactEvent;
import com.eaio.platform.events.PlatformEvent;
import com.eaio.platform.infrastructure.persistence.EventDeliveryStore;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.slf4j.MDC;
import org.springframework.context.ApplicationEventPublisher;
import org.springframework.stereotype.Component;
import org.springframework.transaction.event.TransactionPhase;
import org.springframework.transaction.event.TransactionalEventListener;

@Component
public class PlatformEventDispatcher {

    private static final Logger log = LoggerFactory.getLogger(PlatformEventDispatcher.class);

    private final EventDeliveryStore deliveries;
    private final ApplicationEventPublisher events;
    private final EventParams params;
    private final IdGenerator idGenerator;

    public PlatformEventDispatcher(EventDeliveryStore deliveries, ApplicationEventPublisher events,
            EventParams params, IdGenerator idGenerator) {
        this.deliveries = deliveries;
        this.events = events;
        this.params = params;
        this.idGenerator = idGenerator;
    }

    @TransactionalEventListener(phase = TransactionPhase.AFTER_COMMIT)
    public void onRegistered(DeliveryRegistration registration) {
        deliver(registration.event());
    }

    public boolean deliver(PlatformEvent event) {
        EventDelivery row = deliveries.rowByEventId(event.eventId());
        int attempt = row == null || row.getAttemptCount() == null ? 1 : row.getAttemptCount();
        int maxAttempt = row == null || row.getMaxAttempt() == null ? params.retryMax() : row.getMaxAttempt();
        try {
            events.publishEvent(event);
        } catch (RuntimeException e) {
            String message = "第 " + attempt + " 次投递失败：" + describe(e);
            if (row == null) {
                if (event instanceof InternalFactEvent) {
                    log.error("内部事实事件投递失败（不进发件箱、没有重试语义）：eventType={} eventId={} 错误={}",
                            event.getClass().getName(), event.eventId(), message);
                } else {
                    log.error("投递失败且没有登记行（无法排重投）：eventType={} eventId={} 错误={}",
                            event.getClass().getName(), event.eventId(), message);
                }
                return false;
            }
            recordFailure(event, attempt, maxAttempt, message);
            return false;
        }
        if (row == null) {
            if (event instanceof InternalFactEvent) {
                log.debug("内部事实事件已同步广播（不进发件箱，无登记行）：eventType={} eventId={}",
                        event.getClass().getName(), event.eventId());
            } else {
                log.warn("投递成功但没有登记行（无发件箱登记的发布路径）：eventType={} eventId={}",
                        event.getClass().getName(), event.eventId());
            }
            return true;
        }
        if (deliveries.markDone(event.eventId())) {
            log.info("事件投递完成：eventType={} eventId={} attempt={}", event.getClass().getName(), event.eventId(),
                    attempt);
        } else {
            log.warn("事件投递成功但登记行状态已不是 RETRYING（重复投递或已被人工处置）：eventId={}",
                    event.eventId());
        }
        return true;
    }


    private void recordFailure(PlatformEvent event, int attempt, int maxAttempt, String message) {
        int next = attempt + 1;
        if (next > maxAttempt) {
            if (deliveries.markDead(event.eventId(), attempt, message)) {
                log.error("事件投递达到上限，转死信（只能人工重放）：eventType={} eventId={} attempt={} maxAttempt={}",
                        event.getClass().getName(), event.eventId(), attempt, maxAttempt);
                publishDeadLettered(event, attempt, message);
            } else {
                log.warn("事件转死信未生效（状态已被别的流程改写）：eventId={}", event.eventId());
            }
            return;
        }
        Instant nextRetryTime = JobRetryPolicy.nextRetryAt(Instant.now(), params.backoffSeconds(), attempt);
        if (deliveries.markRetry(event.eventId(), next, nextRetryTime, message)) {
            log.warn("事件投递失败，已排入重投：eventType={} eventId={} 下次={} 错误={}",
                    event.getClass().getName(), event.eventId(), nextRetryTime, message);
        } else {
            log.warn("事件投递失败但排重投未生效（状态已被别的流程改写）：eventId={}", event.eventId());
        }
    }

    private void publishDeadLettered(PlatformEvent event, int attempt, String message) {
        try {
            events.publishEvent(new EventDeadLetteredEvent(idGenerator.nextStr(), Instant.now(), event.eventId(),
                    event.getClass().getName(), attempt, message, MDC.get("traceId")));
        } catch (RuntimeException e) {
            log.error("死信事件发布失败（投递记录的终态已写成 DEAD，不影响业务）：eventId={} 原因={}",
                    event.eventId(), e.getMessage());
        }
    }

    private static String describe(Throwable cause) {
        String type = cause.getClass().getSimpleName();
        String message = cause.getMessage();
        return message == null ? type : type + ": " + message;
    }
}
