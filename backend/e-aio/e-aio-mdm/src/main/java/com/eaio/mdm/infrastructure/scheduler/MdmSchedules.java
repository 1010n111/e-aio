package com.eaio.mdm.infrastructure.scheduler;

import java.util.Optional;

import com.eaio.mdm.application.event.FeedService;
import com.eaio.mdm.application.event.OutboxRelay;
import org.springframework.boot.autoconfigure.condition.ConditionalOnProperty;
import org.springframework.scheduling.annotation.Scheduled;
import org.springframework.stereotype.Component;

@Component
@ConditionalOnProperty(name = "spring.datasource.url")
public class MdmSchedules {

    public static final String OUTBOX_RELAY_LOCK = "mdm:outbox:relay";
    public static final String FEED_CLEANUP_LOCK = "mdm:feed:cleanup";

    private final MdmSchedulerLocker locker;
    private final OutboxRelay outboxRelay;
    private final FeedService feedService;

    public MdmSchedules(MdmSchedulerLocker locker, OutboxRelay outboxRelay, FeedService feedService) {
        this.locker = locker;
        this.outboxRelay = outboxRelay;
        this.feedService = feedService;
    }

    @Scheduled(fixedDelayString = "${eaio.mdm.outbox.relay-interval-ms:5000}")
    public void relayOutbox() {
        Optional<MdmSchedulerLocker.LockHandle> handle = locker.tryLock(OUTBOX_RELAY_LOCK);
        if (handle.isEmpty()) {
            return;
        }
        try {
            outboxRelay.pollOnce();
        } finally {
            handle.get().release();
        }
    }

    @Scheduled(cron = "${eaio.mdm.feed.cleanup-cron:0 30 2 * * *}")
    public void cleanupFeed() {
        Optional<MdmSchedulerLocker.LockHandle> handle = locker.tryLock(FEED_CLEANUP_LOCK);
        if (handle.isEmpty()) {
            return;
        }
        try {
            feedService.cleanupExpired();
        } finally {
            handle.get().release();
        }
    }
}
