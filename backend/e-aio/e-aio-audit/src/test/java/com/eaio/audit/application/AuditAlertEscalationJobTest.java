package com.eaio.audit.application;

import com.eaio.audit.infrastructure.scheduler.AuditSchedulerLocker;
import com.eaio.platform.api.dto.JobContext;
import java.time.Duration;
import java.time.Instant;
import java.util.Map;
import java.util.Optional;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyInt;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

class AuditAlertEscalationJobTest {

    private AuditJobSettings settings;
    private AuditSchedulerLocker locker;
    private AuditAlertEscalationService escalationService;
    private AuditSchedulerLocker.LockHandle handle;
    private AuditAlertEscalationJob job;

    @BeforeEach
    void setUp() {
        settings = mock(AuditJobSettings.class);
        locker = mock(AuditSchedulerLocker.class);
        escalationService = mock(AuditAlertEscalationService.class);
        handle = mock(AuditSchedulerLocker.LockHandle.class);
        when(settings.alertEscalateEnabled()).thenReturn(true);
        when(settings.escalateAfterMinutes()).thenReturn(1440);
        job = new AuditAlertEscalationJob(settings, locker, escalationService);
    }

    @Test
    void disabledJobSkipsLockAndEscalation() {
        when(settings.alertEscalateEnabled()).thenReturn(false);

        job.run();

        verify(locker, never()).tryLock(any(), any());
        verify(escalationService, never()).escalate(any(), anyInt());
    }

    @Test
    void skipsWhenLockHeld() {
        when(locker.tryLock(eq(AuditSchedulerLocker.ALERT_ESCALATE_LOCK), any(Duration.class)))
                .thenReturn(Optional.empty());

        job.run();

        verify(escalationService, never()).escalate(any(), anyInt());
    }

    @Test
    void escalatesWithConfiguredThresholdAndReleasesLock() {
        when(locker.tryLock(eq(AuditSchedulerLocker.ALERT_ESCALATE_LOCK), any(Duration.class)))
                .thenReturn(Optional.of(handle));

        job.run();

        verify(escalationService).escalate(any(Instant.class), eq(1440));
        verify(handle).release();
    }

    @Test
    void handlerCodeAndExecuteDelegateToRun() {
        assertThat(job.code()).isEqualTo(AuditAlertEscalationJob.CODE);
        when(locker.tryLock(any(), any(Duration.class))).thenReturn(Optional.of(handle));

        job.execute(new JobContext(AuditAlertEscalationJob.CODE, Map.of(), 1L, 0, null, null));

        verify(escalationService).escalate(any(Instant.class), eq(1440));
    }
}
