package com.eaio.audit.application;

import com.eaio.audit.infrastructure.scheduler.AuditSchedulerLocker;
import com.eaio.platform.api.JobHandler;
import com.eaio.platform.api.dto.JobContext;
import java.time.Duration;
import java.util.Optional;
import org.springframework.boot.autoconfigure.condition.ConditionalOnProperty;
import org.springframework.scheduling.annotation.Scheduled;
import org.springframework.stereotype.Component;

@Component
@ConditionalOnProperty(name = "spring.datasource.url")
public class AuditArchiveVerifyJob implements JobHandler {

    public static final String CODE = "audit.archive.verify";

    private static final Duration LOCK_AT_MOST = Duration.ofMinutes(30);

    private final AuditJobSettings settings;
    private final AuditSchedulerLocker locker;
    private final AuditArchiveVerifyService verifyService;

    public AuditArchiveVerifyJob(AuditJobSettings settings, AuditSchedulerLocker locker,
            AuditArchiveVerifyService verifyService) {
        this.settings = settings;
        this.locker = locker;
        this.verifyService = verifyService;
    }

    @Scheduled(cron = "${audit.archive.verify.cron:0 0 4 * * MON}")
    public void schedule() {
        run();
    }

    public void run() {
        if (!settings.archiveVerifyEnabled()) {
            return;
        }
        Optional<AuditSchedulerLocker.LockHandle> handle =
                locker.tryLock(AuditSchedulerLocker.CHAIN_MAINTENANCE_LOCK, LOCK_AT_MOST);
        if (handle.isEmpty()) {
            return;
        }
        try {
            verifyService.verifySample(settings.archiveVerifySample());
        } finally {
            handle.get().release();
        }
    }

    @Override
    public String code() {
        return CODE;
    }

    @Override
    public void execute(JobContext context) {
        run();
    }
}
