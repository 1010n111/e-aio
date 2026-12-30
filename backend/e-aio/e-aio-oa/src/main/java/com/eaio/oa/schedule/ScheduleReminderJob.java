package com.eaio.oa.schedule;

import java.time.Duration;
import java.util.Optional;

import com.eaio.oa.support.OaSchedulerLocker;
import org.springframework.boot.autoconfigure.condition.ConditionalOnProperty;
import org.springframework.scheduling.annotation.Scheduled;
import org.springframework.stereotype.Component;

@Component
@ConditionalOnProperty(name = "spring.datasource.url")
public class ScheduleReminderJob {

    public static final String LOCK_NAME = "oa:schedule:reminder";

    private final OaSchedulerLocker locker;
    private final ScheduleService scheduleService;

    public ScheduleReminderJob(OaSchedulerLocker locker, ScheduleService scheduleService) {
        this.locker = locker;
        this.scheduleService = scheduleService;
    }

    @Scheduled(cron = "0 */5 * * * *")
    public void remind() {
        Optional<OaSchedulerLocker.LockHandle> handle = locker.tryLock(LOCK_NAME, Duration.ofMinutes(4));
        if (handle.isEmpty()) {
            return;
        }
        try {
            scheduleService.remindDueSchedules();
        } finally {
            handle.get().release();
        }
    }
}
