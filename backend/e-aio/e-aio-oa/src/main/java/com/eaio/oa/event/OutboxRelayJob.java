package com.eaio.oa.event;

import java.time.Duration;
import java.util.Optional;

import com.eaio.oa.support.OaSchedulerLocker;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.boot.autoconfigure.condition.ConditionalOnProperty;
import org.springframework.scheduling.annotation.Scheduled;
import org.springframework.stereotype.Component;

@Component
@ConditionalOnProperty(name = "spring.datasource.url")
public class OutboxRelayJob {

    public static final String LOCK_NAME = "oa:outbox:relay";
    private static final Duration LOCK_AT_MOST = Duration.ofSeconds(30);

    private static final Logger log = LoggerFactory.getLogger(OutboxRelayJob.class);

    private final OaSchedulerLocker locker;
    private final OutboxRelayService relayService;

    public OutboxRelayJob(OaSchedulerLocker locker, OutboxRelayService relayService) {
        this.locker = locker;
        this.relayService = relayService;
    }

    @Scheduled(fixedDelayString = "#{${eaio.oa.outbox.relay-interval-seconds:10} * 1000}")
    public void relay() {
        Optional<OaSchedulerLocker.LockHandle> handle = locker.tryLock(LOCK_NAME, LOCK_AT_MOST);
        if (handle.isEmpty()) {
            return;
        }
        try {
            relayService.relayOnce();
        } catch (RuntimeException ex) {
            log.error("OA outbox 中继轮询失败", ex);
        } finally {
            handle.get().release();
        }
    }
}
