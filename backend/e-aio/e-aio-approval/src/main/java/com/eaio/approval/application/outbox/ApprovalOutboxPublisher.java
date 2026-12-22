package com.eaio.approval.application.outbox;

import java.time.Instant;
import java.util.List;
import java.util.Optional;

import com.baomidou.mybatisplus.core.conditions.query.LambdaQueryWrapper;
import com.baomidou.mybatisplus.core.conditions.update.LambdaUpdateWrapper;
import com.eaio.approval.api.events.ApprovalCompletedEvent;
import com.eaio.approval.domain.outbox.ApprovalOutboxEvent;
import com.eaio.approval.infrastructure.persistence.mapper.ApprovalOutboxEventMapper;
import com.eaio.common.json.JsonUtils;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.boot.autoconfigure.condition.ConditionalOnProperty;
import org.springframework.context.ApplicationEventPublisher;
import org.springframework.scheduling.annotation.Scheduled;
import org.springframework.stereotype.Component;
import org.springframework.transaction.annotation.Transactional;

@Component
@ConditionalOnProperty(name = "spring.datasource.url")
public class ApprovalOutboxPublisher {

    private static final Logger log = LoggerFactory.getLogger(ApprovalOutboxPublisher.class);
    private static final int MAX_RETRIES = 5;
    private static final int[] BACKOFF_SECONDS = {30, 120, 600, 3600, 21600};

    private final ApprovalOutboxEventMapper outboxMapper;
    private final ApplicationEventPublisher eventPublisher;
    private final ApprovalOutboxLocker locker;

    public ApprovalOutboxPublisher(ApprovalOutboxEventMapper outboxMapper,
            ApplicationEventPublisher eventPublisher, ApprovalOutboxLocker locker) {
        this.outboxMapper = outboxMapper;
        this.eventPublisher = eventPublisher;
        this.locker = locker;
    }

    @Scheduled(fixedDelay = 1000)
    public void scheduledPoll() {
        Optional<ApprovalOutboxLocker.LockHandle> handle = locker.tryLock();
        if (handle.isEmpty()) {
            return;
        }
        try {
            pollOnce();
        } catch (RuntimeException ex) {
            log.error("审批发件箱轮询失败", ex);
        } finally {
            handle.get().release();
        }
    }

    @Transactional
    public void pollOnce() {
        Instant now = Instant.now();
        List<ApprovalOutboxEvent> rows = outboxMapper.selectList(new LambdaQueryWrapper<ApprovalOutboxEvent>()
                .eq(ApprovalOutboxEvent::getStatus, "PENDING")
                .and(w -> w.isNull(ApprovalOutboxEvent::getNextRetryAt)
                        .or().le(ApprovalOutboxEvent::getNextRetryAt, now))
                .orderByAsc(ApprovalOutboxEvent::getOccurredAt)
                .orderByAsc(ApprovalOutboxEvent::getId)
                .last("LIMIT 100 FOR UPDATE SKIP LOCKED"));
        for (ApprovalOutboxEvent row : rows) {
            try {
                publish(row);
            } catch (RuntimeException ex) {
                markFailed(row, ex);
            }
        }
    }

    private void publish(ApprovalOutboxEvent row) {
        ApprovalCompletedEvent event = JsonUtils.fromJson(row.getPayloadJson(), ApprovalCompletedEvent.class);
        eventPublisher.publishEvent(event);
        outboxMapper.update(null, new LambdaUpdateWrapper<ApprovalOutboxEvent>()
                .eq(ApprovalOutboxEvent::getId, row.getId())
                .set(ApprovalOutboxEvent::getStatus, "PUBLISHED")
                .set(ApprovalOutboxEvent::getPublishedAt, Instant.now())
                .set(ApprovalOutboxEvent::getAwaitingConsumer, false)
                .set(ApprovalOutboxEvent::getLastError, null));
    }

    private void markFailed(ApprovalOutboxEvent row, RuntimeException ex) {
        int retryCount = (row.getRetryCount() == null ? 0 : row.getRetryCount()) + 1;
        boolean dead = retryCount >= MAX_RETRIES;
        Instant now = Instant.now();
        LambdaUpdateWrapper<ApprovalOutboxEvent> update = new LambdaUpdateWrapper<ApprovalOutboxEvent>()
                .eq(ApprovalOutboxEvent::getId, row.getId())
                .set(ApprovalOutboxEvent::getRetryCount, retryCount)
                .set(ApprovalOutboxEvent::getLastError, truncate(ex.getMessage(), 512));
        if (dead) {
            update.set(ApprovalOutboxEvent::getStatus, "DEAD");
            log.error("审批发件箱事件进入死信 eventId={} eventType={}", row.getEventId(), row.getEventType(), ex);
        } else {
            update.set(ApprovalOutboxEvent::getNextRetryAt, now.plusSeconds(backoffSeconds(retryCount)));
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
}
