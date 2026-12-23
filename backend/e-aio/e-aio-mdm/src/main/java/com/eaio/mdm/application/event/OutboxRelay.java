package com.eaio.mdm.application.event;

import java.time.Duration;
import java.time.Instant;
import java.util.List;

import com.baomidou.mybatisplus.core.conditions.query.LambdaQueryWrapper;
import com.eaio.common.json.JsonUtils;
import com.eaio.mdm.api.events.MasterDataChangedEvent;
import com.eaio.mdm.api.events.MasterDataTypeChangedEvent;
import com.eaio.mdm.domain.event.MdOutbox;
import com.eaio.mdm.infrastructure.persistence.mapper.MdOutboxMapper;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.boot.autoconfigure.condition.ConditionalOnProperty;
import org.springframework.context.ApplicationEventPublisher;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

@Service
@ConditionalOnProperty(name = "spring.datasource.url")
public class OutboxRelay {

    static final int BATCH_SIZE = 100;
    static final int ERROR_MAX_LENGTH = 1000;
    private static final long[] BACKOFF_SECONDS = {60L, 300L, 1800L, 7200L, 21600L};
    private static final String STATUS_PENDING = "PENDING";
    private static final String STATUS_FAILED = "FAILED";
    private static final String STATUS_DELIVERED = "DELIVERED";
    private static final String STATUS_DEAD = "DEAD";

    private final MdOutboxMapper outboxMapper;
    private final ApplicationEventPublisher eventPublisher;
    private final int maxAttempts;

    public OutboxRelay(MdOutboxMapper outboxMapper, ApplicationEventPublisher eventPublisher,
            @Value("${eaio.mdm.outbox.max-attempts:6}") int maxAttempts) {
        this.outboxMapper = outboxMapper;
        this.eventPublisher = eventPublisher;
        this.maxAttempts = maxAttempts;
    }

    @Transactional(rollbackFor = Exception.class)
    public int pollOnce() {
        Instant now = Instant.now();
        List<MdOutbox> due = outboxMapper.selectList(new LambdaQueryWrapper<MdOutbox>()
                .in(MdOutbox::getStatus, STATUS_PENDING, STATUS_FAILED)
                .and(w -> w.isNull(MdOutbox::getNextRetryAt).or().le(MdOutbox::getNextRetryAt, now))
                .orderByAsc(MdOutbox::getId)
                .last("LIMIT 100 FOR UPDATE SKIP LOCKED"));
        int delivered = 0;
        for (MdOutbox row : due) {
            try {
                eventPublisher.publishEvent(deserialize(row));
                row.setStatus(STATUS_DELIVERED);
                row.setDeliveredAt(now);
                row.setLastError(null);
                row.setNextRetryAt(null);
                outboxMapper.updateById(row);
                delivered++;
            } catch (RuntimeException ex) {
                markFailed(row, ex, now);
            }
        }
        return delivered;
    }

    private Object deserialize(MdOutbox row) {
        String eventType = row.getEventType();
        if (MasterDataChangedEvent.class.getSimpleName().equals(eventType)) {
            return JsonUtils.fromJson(row.getPayloadJson(), MasterDataChangedEvent.class);
        }
        if (MasterDataTypeChangedEvent.class.getSimpleName().equals(eventType)) {
            return JsonUtils.fromJson(row.getPayloadJson(), MasterDataTypeChangedEvent.class);
        }
        throw new IllegalStateException("未知事件类型: " + eventType);
    }

    private void markFailed(MdOutbox row, RuntimeException ex, Instant now) {
        int attempts = (row.getAttempts() == null ? 0 : row.getAttempts()) + 1;
        row.setAttempts(attempts);
        row.setLastError(truncate(ex.getMessage() == null ? ex.getClass().getName() : ex.getMessage()));
        if (attempts >= maxAttempts) {
            row.setStatus(STATUS_DEAD);
            row.setNextRetryAt(null);
        } else {
            row.setStatus(STATUS_FAILED);
            long backoff = BACKOFF_SECONDS[Math.min(attempts - 1, BACKOFF_SECONDS.length - 1)];
            row.setNextRetryAt(now.plus(Duration.ofSeconds(backoff)));
        }
        outboxMapper.updateById(row);
    }

    private String truncate(String message) {
        return message.length() <= ERROR_MAX_LENGTH ? message : message.substring(0, ERROR_MAX_LENGTH);
    }
}
