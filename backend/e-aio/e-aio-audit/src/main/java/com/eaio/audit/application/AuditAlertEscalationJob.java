package com.eaio.audit.application;

import com.eaio.audit.infrastructure.scheduler.AuditSchedulerLocker;
import com.eaio.platform.api.JobHandler;
import com.eaio.platform.api.dto.JobContext;
import java.time.Duration;
import java.time.Instant;
import java.util.Optional;
import org.springframework.boot.autoconfigure.condition.ConditionalOnProperty;
import org.springframework.scheduling.annotation.Scheduled;
import org.springframework.stereotype.Component;

@Component
@ConditionalOnProperty(name = "spring.datasource.url")
public class AuditAlertEscalationJob implements JobHandler {

    public static final String CODE = "audit.alert.escalate";

    private static final Duration LOCK_AT_MOST = Duration.ofMinutes(10);

    private final AuditJobSettings settings;
    private final AuditSchedulerLocker locker;
    private final AuditAlertEscalationService escalationService;

    public AuditAlertEscalationJob(AuditJobSettings settings, AuditSchedulerLocker locker,
            AuditAlertEscalationService escalationService) {
        this.settings = settings;
        this.locker = locker;
        this.escalationService = escalationService;
    }

    @Scheduled(cron = "${audit.alert.escalate.cron:0 0 * * * *}")
    public void schedule() {
        run();
    }

    public void run() {
        if (!settings.alertEscalateEnabled()) {
            return;
        }
        Optional<AuditSchedulerLocker.LockHandle> handle =
                locker.tryLock(AuditSchedulerLocker.ALERT_ESCALATE_LOCK, LOCK_AT_MOST);
        if (handle.isEmpty()) {
            return;
        }
        try {
            escalationService.escalate(Instant.now(), settings.escalateAfterMinutes());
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
