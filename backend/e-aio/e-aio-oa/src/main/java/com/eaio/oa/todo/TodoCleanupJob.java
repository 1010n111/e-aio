package com.eaio.oa.todo;

import java.time.Duration;
import java.util.Optional;

import com.eaio.oa.support.OaProperties;
import com.eaio.oa.support.OaSchedulerLocker;
import org.springframework.boot.autoconfigure.condition.ConditionalOnProperty;
import org.springframework.scheduling.annotation.Scheduled;
import org.springframework.stereotype.Component;

@Component
@ConditionalOnProperty(name = "spring.datasource.url")
public class TodoCleanupJob {

    public static final String LOCK_NAME = "oa:todo:cleanup";

    private final OaSchedulerLocker locker;
    private final TodoService todoService;
    private final OaProperties properties;

    public TodoCleanupJob(OaSchedulerLocker locker, TodoService todoService, OaProperties properties) {
        this.locker = locker;
        this.todoService = todoService;
        this.properties = properties;
    }

    @Scheduled(cron = "${eaio.oa.todo.cleanup-cron:0 0 3 * * *}")
    public void cleanup() {
        Optional<OaSchedulerLocker.LockHandle> handle = locker.tryLock(LOCK_NAME, Duration.ofMinutes(5));
        if (handle.isEmpty()) {
            return;
        }
        try {
            int total = 0;
            int deleted;
            do {
                deleted = todoService.cleanupExpired(properties.getTodo().getRetentionDays());
                total += deleted;
            } while (deleted > 0);
        } finally {
            handle.get().release();
        }
    }
}
