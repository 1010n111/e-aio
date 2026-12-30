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
public class AuditChainVerifyJob implements JobHandler {

    public static final String CODE = "audit.chain.verify";

    private static final Duration LOCK_AT_MOST = Duration.ofMinutes(30);

    private final AuditJobSettings settings;
    private final AuditSchedulerLocker locker;
    private final AuditChainVerifyService verifyService;

    public AuditChainVerifyJob(AuditJobSettings settings, AuditSchedulerLocker locker,
            AuditChainVerifyService verifyService) {
        this.settings = settings;
        this.locker = locker;
        this.verifyService = verifyService;
    }

    @Scheduled(cron = "${audit.chain.verify.cron:0 30 2 * * *}")
    public void schedule() {
        run();
    }

    public void run() {
        if (!settings.chainVerifyEnabled()) {
            return;
        }
        Optional<AuditSchedulerLocker.LockHandle> handle =
                locker.tryLock(AuditSchedulerLocker.CHAIN_MAINTENANCE_LOCK, LOCK_AT_MOST);
        if (handle.isEmpty()) {
            return;
        }
        try {
            verifyService.verifyAll();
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
