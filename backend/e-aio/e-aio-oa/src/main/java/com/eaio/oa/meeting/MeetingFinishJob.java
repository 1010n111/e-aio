package com.eaio.oa.meeting;

import java.time.Duration;
import java.util.Optional;

import com.eaio.oa.support.OaSchedulerLocker;
import org.springframework.boot.autoconfigure.condition.ConditionalOnProperty;
import org.springframework.scheduling.annotation.Scheduled;
import org.springframework.stereotype.Component;

@Component
@ConditionalOnProperty(name = "spring.datasource.url")
public class MeetingFinishJob {

    public static final String LOCK_NAME = "oa:meeting:finish";

    private final OaSchedulerLocker locker;
    private final MeetingService meetingService;

    public MeetingFinishJob(OaSchedulerLocker locker, MeetingService meetingService) {
        this.locker = locker;
        this.meetingService = meetingService;
    }

    @Scheduled(cron = "0 0 * * * *")
    public void finishExpired() {
        Optional<OaSchedulerLocker.LockHandle> handle = locker.tryLock(LOCK_NAME, Duration.ofMinutes(55));
        if (handle.isEmpty()) {
            return;
        }
        try {
            meetingService.finishExpired();
        } finally {
            handle.get().release();
        }
    }
}
