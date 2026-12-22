package com.eaio.platform.application.event;

import java.time.Duration;
import java.time.Instant;
import java.util.List;
import java.util.Optional;

import com.eaio.common.json.JsonUtils;
import com.eaio.platform.api.JobHandler;
import com.eaio.platform.api.dto.JobContext;
import com.eaio.platform.domain.event.EventDelivery;
import com.eaio.platform.domain.event.EventDeliveryStatus;
import com.eaio.platform.domain.job.JobLockHandle;
import com.eaio.platform.domain.job.JobLockWindow;
import com.eaio.platform.events.EventTypes;
import com.eaio.platform.events.PlatformEvent;
import com.eaio.platform.infrastructure.persistence.EventDeliveryStore;
import com.eaio.platform.infrastructure.scheduler.JobLocker;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.stereotype.Component;

@Component
public class EventRetryScanner implements JobHandler {

    public static final String CODE = "platform.event.retry";

    static final String SCAN_LOCK = JobLockWindow.INTERNAL_LOCK_PREFIX + "event-retry-scan";

    static final Duration SCAN_LOCK_AT_MOST = Duration.ofSeconds(120);

    private static final int RETRY_BATCH_SIZE = 100;

    private static final int CLEAN_BATCH_SIZE = 1000;

    private static final int CLEAN_MAX_BATCHES = 100;

    private static final Logger log = LoggerFactory.getLogger(EventRetryScanner.class);

    private final EventDeliveryStore deliveries;
    private final PlatformEventDispatcher dispatcher;
    private final EventParams params;
    private final JobLocker locker;

    public EventRetryScanner(EventDeliveryStore deliveries, PlatformEventDispatcher dispatcher, EventParams params,
            JobLocker locker) {
        this.deliveries = deliveries;
        this.dispatcher = dispatcher;
        this.params = params;
        this.locker = locker;
    }

    @Override
    public String code() {
        return CODE;
    }

    @Override
    public void execute(JobContext ctx) {
        scan(ctx);
    }

    public int scanOnce() {
        return scan(null);
    }


    private int scan(JobContext ctx) {
        if (!deliveries.available()) {
            log.warn("事件重投扫描跳过：未配置数据库（无 EventDeliveryMapper）");
            return 0;
        }
        Optional<JobLockHandle> lock = locker.tryLock(SCAN_LOCK, SCAN_LOCK_AT_MOST);
        if (lock.isEmpty()) {
            log.debug("事件重投扫描跳过：锁 {} 被其他实例持有（下一轮再试）", SCAN_LOCK);
            return 0;
        }
        try {
            int delivered = retryDue(ctx);
            cleanDone(ctx);
            return delivered;
        } finally {
            lock.get().release();
        }
    }

    private int retryDue(JobContext ctx) {
        List<EventDelivery> due = deliveries.dueRetries(RETRY_BATCH_SIZE);
        int delivered = 0;
        for (EventDelivery row : due) {
            if (expired(ctx)) {
                log.warn("事件重投扫描超时退出：本轮 {} 条未处理（下一轮继续）", due.size() - delivered);
                break;
            }
            if (!EventDeliveryStatus.RETRYING.name().equals(row.getStatus())) {
                continue;
            }
            int attempt = row.getAttemptCount() == null ? 1 : row.getAttemptCount();
            int maxAttempt = row.getMaxAttempt() == null ? params.retryMax() : row.getMaxAttempt();
            if (attempt > maxAttempt) {
                deliveries.markDead(row.getEventId(), attempt,
                        "尝试次数 " + attempt + " 已超过上限 " + maxAttempt + "（扫描时判定，不再投递）");
                log.error("事件尝试次数超过上限，直接转死信：eventId={} attempt={} maxAttempt={}", row.getEventId(),
                        attempt, maxAttempt);
                continue;
            }
            PlatformEvent event = deserialize(row);
            if (event == null) {
                continue;
            }
            if (dispatcher.deliver(event)) {
                delivered++;
            }
        }
        return delivered;
    }

    private PlatformEvent deserialize(EventDelivery row) {
        String eventType = row.getEventType();
        int attempt = row.getAttemptCount() == null ? 1 : row.getAttemptCount();
        Optional<Class<? extends PlatformEvent>> type = EventTypes.resolve(eventType);
        if (type.isEmpty()) {
            String reason = "事件类型未在代码注册表中登记：" + eventType;
            deliveries.markDead(row.getEventId(), attempt, "载荷反序列化失败：" + reason);
            log.error("事件载荷无法反序列化，转死信（不无限重试）：eventId={} eventType={} 原因={}",
                    row.getEventId(), eventType, reason);
            return null;
        }
        try {
            return JsonUtils.fromJson(row.getPayloadJson(), type.get());
        } catch (RuntimeException e) {
            deliveries.markDead(row.getEventId(), attempt, "载荷反序列化失败：" + describe(e));
            log.error("事件载荷无法反序列化，转死信（不无限重试）：eventId={} eventType={} 原因={}",
                    row.getEventId(), eventType, describe(e));
            return null;
        }
    }

    private void cleanDone(JobContext ctx) {
        int retainDays = params.retainDays();
        Instant before = Instant.now().minus(Duration.ofDays(retainDays));
        long deleted = 0;
        int batches = 0;
        int current;
        do {
            current = deliveries.deleteDoneBatchBefore(before, CLEAN_BATCH_SIZE);
            deleted += current;
            batches++;
        } while (current == CLEAN_BATCH_SIZE && batches < CLEAN_MAX_BATCHES && !expired(ctx));
        if (deleted > 0) {
            log.info("事件投递记录清理完成：保留 {} 天，删除 {} 行（{} 批）", retainDays, deleted, batches);
        }
    }

    private static boolean expired(JobContext ctx) {
        return ctx != null && ctx.expired();
    }

    private static String describe(Throwable cause) {
        String type = cause.getClass().getSimpleName();
        String message = cause.getMessage();
        return message == null ? type : type + ": " + message;
    }
}
