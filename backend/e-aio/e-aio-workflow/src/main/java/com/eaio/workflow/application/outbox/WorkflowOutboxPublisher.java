package com.eaio.workflow.application.outbox;

import java.time.Instant;
import java.util.List;
import java.util.Map;
import java.util.Optional;

import com.baomidou.mybatisplus.core.conditions.query.LambdaQueryWrapper;
import com.baomidou.mybatisplus.core.conditions.update.LambdaUpdateWrapper;
import com.eaio.common.json.JsonUtils;
import com.eaio.workflow.api.events.ProcessCompletedEvent;
import com.eaio.workflow.domain.outbox.WorkflowOutboxEvent;
import com.eaio.workflow.infrastructure.persistence.mapper.WorkflowOutboxEventMapper;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.boot.autoconfigure.condition.ConditionalOnProperty;
import org.springframework.context.ApplicationEventPublisher;
import org.springframework.scheduling.annotation.Scheduled;
import org.springframework.stereotype.Component;
import org.springframework.transaction.annotation.Transactional;

@Component
@ConditionalOnProperty(name = "spring.datasource.url")
public class WorkflowOutboxPublisher {

    private static final Logger log = LoggerFactory.getLogger(WorkflowOutboxPublisher.class);
    private static final int MAX_RETRIES = 5;
    private static final int[] BACKOFF_SECONDS = {30, 120, 600, 3600, 21600};

    private final WorkflowOutboxEventMapper outboxMapper;
    private final ApplicationEventPublisher eventPublisher;
    private final WorkflowOutboxLocker locker;

    public WorkflowOutboxPublisher(WorkflowOutboxEventMapper outboxMapper,
            ApplicationEventPublisher eventPublisher, WorkflowOutboxLocker locker) {
        this.outboxMapper = outboxMapper;
        this.eventPublisher = eventPublisher;
        this.locker = locker;
    }

    @Scheduled(fixedDelay = 1000)
    public void scheduledPoll() {
        Optional<WorkflowOutboxLocker.LockHandle> handle = locker.tryLock();
        if (handle.isEmpty()) {
            return;
        }
        try {
            pollOnce();
        } catch (RuntimeException ex) {
            log.error("流程发件箱轮询失败", ex);
        } finally {
            handle.get().release();
        }
    }

    @Transactional
    public void pollOnce() {
        Instant now = Instant.now();
        List<WorkflowOutboxEvent> rows = outboxMapper.selectList(new LambdaQueryWrapper<WorkflowOutboxEvent>()
                .eq(WorkflowOutboxEvent::getStatus, "PENDING")
                .and(w -> w.isNull(WorkflowOutboxEvent::getNextRetryAt)
                        .or().le(WorkflowOutboxEvent::getNextRetryAt, now))
                .orderByAsc(WorkflowOutboxEvent::getOccurredAt)
                .orderByAsc(WorkflowOutboxEvent::getId)
                .last("LIMIT 100 FOR UPDATE SKIP LOCKED"));
        for (WorkflowOutboxEvent row : rows) {
            try {
                publish(row);
            } catch (RuntimeException ex) {
                markFailed(row, ex);
            }
        }
    }

    private void publish(WorkflowOutboxEvent row) {
        ProcessCompletedEvent event = toEvent(row.getPayloadJson());
        eventPublisher.publishEvent(event);
        outboxMapper.update(null, new LambdaUpdateWrapper<WorkflowOutboxEvent>()
                .eq(WorkflowOutboxEvent::getId, row.getId())
                .set(WorkflowOutboxEvent::getStatus, "PUBLISHED")
                .set(WorkflowOutboxEvent::getPublishedAt, Instant.now())
                .set(WorkflowOutboxEvent::getAwaitingConsumer, false)
                .set(WorkflowOutboxEvent::getLastError, null));
    }

    private static ProcessCompletedEvent toEvent(String payloadJson) {
        Map<String, Object> map = JsonUtils.toMap(payloadJson);
        return new ProcessCompletedEvent(
                stringValue(map.get("eventId")),
                instantValue(map.get("occurredAt")),
                longValue(map.get("instanceId")),
                stringValue(map.get("defKey")),
                intValue(map.get("defVersion")),
                stringValue(map.get("bizType")),
                stringValue(map.get("bizId")),
                stringValue(map.get("source")),
                stringValue(map.get("status")),
                stringValue(map.get("result")),
                longValue(map.get("initiatorId")),
                longValue(map.get("orgId")),
                longValue(map.get("operatorId")),
                stringValue(map.get("reason")),
                instantValue(map.get("endedAt")));
    }

    private void markFailed(WorkflowOutboxEvent row, RuntimeException ex) {
        int retryCount = (row.getRetryCount() == null ? 0 : row.getRetryCount()) + 1;
        boolean dead = retryCount >= MAX_RETRIES;
        Instant now = Instant.now();
        LambdaUpdateWrapper<WorkflowOutboxEvent> update = new LambdaUpdateWrapper<WorkflowOutboxEvent>()
                .eq(WorkflowOutboxEvent::getId, row.getId())
                .set(WorkflowOutboxEvent::getRetryCount, retryCount)
                .set(WorkflowOutboxEvent::getLastError, truncate(ex.getMessage(), 512));
        if (dead) {
            update.set(WorkflowOutboxEvent::getStatus, "DEAD");
            log.error("流程发件箱事件进入死信 eventId={} eventType={}", row.getEventId(), row.getEventType(), ex);
        } else {
            update.set(WorkflowOutboxEvent::getNextRetryAt, now.plusSeconds(backoffSeconds(retryCount)));
        }
        outboxMapper.update(null, update);
    }

    private static int backoffSeconds(int retryCount) {
        int index = Math.max(0, Math.min(BACKOFF_SECONDS.length - 1, retryCount - 1));
        return BACKOFF_SECONDS[index];
    }

    private static String truncate(String value, int max) {
        if (value == null || value.length() <= max) {
            return value;
        }
        return value.substring(0, max);
    }

    private static String stringValue(Object value) {
        return value == null ? null : String.valueOf(value);
    }

    private static Instant instantValue(Object value) {
        if (value == null) {
            return null;
        }
        return Instant.parse(String.valueOf(value));
    }

    private static Long longValue(Object value) {
        if (value == null) {
            return null;
        }
        if (value instanceof Number number) {
            return number.longValue();
        }
        return Long.valueOf(String.valueOf(value));
    }

    private static Integer intValue(Object value) {
        if (value == null) {
            return null;
        }
        if (value instanceof Number number) {
            return number.intValue();
        }
        return Integer.valueOf(String.valueOf(value));
    }
}
