package com.eaio.oa.event;

import java.time.Instant;
import java.util.List;

import com.eaio.common.json.JsonUtils;
import com.eaio.oa.api.events.DocUploadedEvent;
import com.eaio.oa.support.OaProperties;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.boot.autoconfigure.condition.ConditionalOnProperty;
import org.springframework.context.ApplicationEventPublisher;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

@Service
@ConditionalOnProperty(name = "spring.datasource.url")
public class OutboxRelayService {

    private static final Logger log = LoggerFactory.getLogger(OutboxRelayService.class);
    private static final int[] BACKOFF_SECONDS = {60, 300, 900, 3600, 21600};
    private static final String STATUS_DEAD = "DEAD";
    private static final int ERROR_MAX_LENGTH = 512;

    private final OutboxMapper outboxMapper;
    private final ApplicationEventPublisher eventPublisher;
    private final OaProperties properties;

    public OutboxRelayService(OutboxMapper outboxMapper, ApplicationEventPublisher eventPublisher,
            OaProperties properties) {
        this.outboxMapper = outboxMapper;
        this.eventPublisher = eventPublisher;
        this.properties = properties;
    }

    @Transactional
    public int relayOnce() {
        List<OutboxEvent> rows = outboxMapper.selectPendingForUpdate();
        for (OutboxEvent row : rows) {
            process(row);
        }
        return rows.size();
    }

    private void process(OutboxEvent row) {
        try {
            DocUploadedEvent event = deserialize(row);
            eventPublisher.publishEvent(event);
            int updated = outboxMapper.markPublished(row.getId());
            if (updated == 0) {
                log.debug("outbox 行已被其他中继处理，跳过标记 eventId={}", row.getEventId());
            }
        } catch (RuntimeException ex) {
            markFailed(row, ex);
        }
    }

    private DocUploadedEvent deserialize(OutboxEvent row) {
        if (!OutboxAppender.EVENT_TYPE_DOC_UPLOADED.equals(row.getEventType())) {
            throw new IllegalArgumentException("不支持的事件类型: " + row.getEventType());
        }
        DocUploadedEvent event;
        try {
            event = JsonUtils.fromJson(row.getPayloadJson(), DocUploadedEvent.class);
        } catch (RuntimeException ex) {
            throw new IllegalArgumentException("事件载荷反序列化失败: " + ex.getMessage(), ex);
        }
        if (event == null || isBlank(event.eventId()) || event.docId() == null || event.fileId() == null
                || isBlank(event.name()) || event.uploadedBy() == null || event.versionNo() == null
                || event.occurredAt() == null) {
            throw new IllegalArgumentException("事件载荷字段不完整");
        }
        return event;
    }

    private void markFailed(OutboxEvent row, RuntimeException ex) {
        int attempts = (row.getAttempts() == null ? 0 : row.getAttempts()) + 1;
        int maxAttempts = Math.max(1, properties.getOutbox().getMaxAttempts());
        boolean dead = attempts >= maxAttempts;
        Instant now = Instant.now();
        Instant nextRetryAt = dead ? null : now.plusSeconds(backoffSeconds(attempts));
        String status = dead ? STATUS_DEAD : OutboxAppender.STATUS_PENDING;
        String error = truncate(ex.getMessage(), ERROR_MAX_LENGTH);
        int updated = outboxMapper.markFailed(row.getId(), attempts, nextRetryAt, error, status);
        if (updated == 0) {
            log.debug("outbox 失败状态更新未命中 PENDING 行 eventId={}", row.getEventId());
            return;
        }
        if (dead) {
            log.error("OA outbox 事件进入死信 eventId={} eventType={} attempts={}",
                    row.getEventId(), row.getEventType(), attempts, ex);
        } else {
            log.warn("OA outbox 事件投递失败，将在 {}s 后重试 eventId={} attempts={}",
                    backoffSeconds(attempts), row.getEventId(), attempts);
        }
    }

    private static long backoffSeconds(int attempts) {
        int index = Math.max(0, Math.min(BACKOFF_SECONDS.length - 1, attempts - 1));
        return BACKOFF_SECONDS[index];
    }

    private static boolean isBlank(String value) {
        return value == null || value.isBlank();
    }

    private static String truncate(String value, int max) {
        if (value == null || value.length() <= max) {
            return value;
        }
        return value.substring(0, max);
    }
}
