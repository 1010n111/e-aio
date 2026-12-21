package com.eaio.iam.application.event;

import com.baomidou.mybatisplus.core.conditions.query.LambdaQueryWrapper;
import com.baomidou.mybatisplus.core.conditions.update.LambdaUpdateWrapper;
import com.eaio.common.json.JsonUtils;
import com.eaio.iam.events.PermissionChangedEvent;
import com.eaio.iam.infrastructure.persistence.entity.EventOutbox;
import com.eaio.iam.infrastructure.persistence.mapper.EventOutboxMapper;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.boot.autoconfigure.condition.ConditionalOnProperty;
import org.springframework.context.ApplicationEventPublisher;
import org.springframework.scheduling.annotation.Scheduled;
import org.springframework.stereotype.Component;
import org.springframework.transaction.annotation.Transactional;

import java.time.Instant;
import java.util.List;

@Component
@ConditionalOnProperty(name = "spring.datasource.url")
public class OutboxPublisher {

    private static final Logger LOG = LoggerFactory.getLogger(OutboxPublisher.class);
    private static final int MAX_RETRIES = 5;
    private static final int[] BACKOFF_SECONDS = {1, 5, 30, 120, 600};

    private final EventOutboxMapper outboxMapper;
    private final ApplicationEventPublisher eventPublisher;

    public OutboxPublisher(EventOutboxMapper outboxMapper, ApplicationEventPublisher eventPublisher) {
        this.outboxMapper = outboxMapper;
        this.eventPublisher = eventPublisher;
    }

    /** 第 retryCount 次失败后的等待秒数（retryCount 从 1 开始）。 */
    public static int backoffSeconds(int retryCount) {
        int index = Math.max(0, Math.min(BACKOFF_SECONDS.length - 1, retryCount - 1));
        return BACKOFF_SECONDS[index];
    }

    @Scheduled(fixedDelay = 1000)
    public void scheduledPoll() {
        try {
            pollOnce();
        } catch (RuntimeException ex) {
            LOG.error("发件箱轮询失败", ex);
        }
    }

    @Transactional
    public void pollOnce() {
        Instant now = Instant.now();
        List<EventOutbox> rows = outboxMapper.selectList(new LambdaQueryWrapper<EventOutbox>()
                .eq(EventOutbox::getStatus, "PENDING")
                .and(w -> w.isNull(EventOutbox::getNextRetryAt)
                        .or().le(EventOutbox::getNextRetryAt, now))
                .orderByAsc(EventOutbox::getOccurredAt)
                .last("LIMIT 200 FOR UPDATE SKIP LOCKED"));
        for (EventOutbox row : rows) {
            try {
                publish(row);
            } catch (RuntimeException ex) {
                markFailed(row, ex);
            }
        }
    }

    private void publish(EventOutbox row) {
        Object event;
        if ("PermissionChangedEvent".equals(row.getEventType())) {
            event = JsonUtils.fromJson(row.getPayloadJson(), PermissionChangedEvent.class);
        } else {
            event = new OutboxEvent(row.getEventId(), row.getEventType(), row.getAggregateType(),
                    row.getAggregateId(), row.getPayloadJson(), row.getOrgId(), row.getOperatorId(),
                    row.getOccurredAt());
        }
        eventPublisher.publishEvent(event);
        Instant now = Instant.now();
        boolean awaiting = row.getEventType() != null
                && row.getEventType().toUpperCase().startsWith("PERMISSION");
        outboxMapper.update(null, new LambdaUpdateWrapper<EventOutbox>()
                .eq(EventOutbox::getId, row.getId())
                .set(EventOutbox::getStatus, "PUBLISHED")
                .set(EventOutbox::getPublishedAt, now)
                .set(EventOutbox::getAwaitingConsumer, awaiting)
                .set(EventOutbox::getLastError, null));
    }

    private void markFailed(EventOutbox row, RuntimeException ex) {
        int retryCount = (row.getRetryCount() == null ? 0 : row.getRetryCount()) + 1;
        boolean dead = retryCount >= MAX_RETRIES;
        Instant now = Instant.now();
        LambdaUpdateWrapper<EventOutbox> update = new LambdaUpdateWrapper<EventOutbox>()
                .eq(EventOutbox::getId, row.getId())
                .set(EventOutbox::getRetryCount, retryCount)
                .set(EventOutbox::getLastError, truncate(ex.getMessage(), 1000));
        if (dead) {
            update.set(EventOutbox::getStatus, "DEAD");
            LOG.error("发件箱事件进入死信 eventId={} eventType={}", row.getEventId(), row.getEventType(), ex);
        } else {
            update.set(EventOutbox::getNextRetryAt, now.plusSeconds(backoffSeconds(retryCount)));
        }
        outboxMapper.update(null, update);
    }

    private static String truncate(String value, int max) {
        if (value == null || value.length() <= max) {
            return value;
        }
        return value.substring(0, max);
    }
}
