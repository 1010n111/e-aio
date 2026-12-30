package com.eaio.audit.application;

import com.eaio.audit.infrastructure.scheduler.AuditSchedulerLocker;
import com.eaio.platform.api.dto.JobContext;
import java.time.Duration;
import java.util.Map;
import java.util.Optional;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

class AuditArchiveVerifyJobTest {

    private AuditJobSettings settings;
    private AuditSchedulerLocker locker;
    private AuditArchiveVerifyService verifyService;
    private AuditSchedulerLocker.LockHandle handle;
    private AuditArchiveVerifyJob job;

    @BeforeEach
    void setUp() {
        settings = mock(AuditJobSettings.class);
        locker = mock(AuditSchedulerLocker.class);
        verifyService = mock(AuditArchiveVerifyService.class);
        handle = mock(AuditSchedulerLocker.LockHandle.class);
        when(settings.archiveVerifyEnabled()).thenReturn(true);
        when(settings.archiveVerifySample()).thenReturn(10);
        job = new AuditArchiveVerifyJob(settings, locker, verifyService);
    }

    @Test
    void disabledJobSkipsLockAndSample() {
        when(settings.archiveVerifyEnabled()).thenReturn(false);

        job.run();

        verify(locker, never()).tryLock(any(), any());
        verify(verifyService, never()).verifySample(org.mockito.ArgumentMatchers.anyInt());
    }

    @Test
    void skipsWhenSharedMaintenanceLockHeld() {
        when(locker.tryLock(eq(AuditSchedulerLocker.CHAIN_MAINTENANCE_LOCK), any(Duration.class)))
                .thenReturn(Optional.empty());

        job.run();

        verify(verifyService, never()).verifySample(org.mockito.ArgumentMatchers.anyInt());
    }

    @Test
    void samplesConfiguredCountAndReleasesLock() {
        when(locker.tryLock(eq(AuditSchedulerLocker.CHAIN_MAINTENANCE_LOCK), any(Duration.class)))
                .thenReturn(Optional.of(handle));

        job.run();

        verify(verifyService).verifySample(10);
        verify(handle).release();
    }

    @Test
    void handlerCodeAndExecuteDelegateToRun() {
        assertThat(job.code()).isEqualTo(AuditArchiveVerifyJob.CODE);
        when(locker.tryLock(any(), any(Duration.class))).thenReturn(Optional.of(handle));

        job.execute(new JobContext(AuditArchiveVerifyJob.CODE, Map.of(), 1L, 0, null, null));

        verify(verifyService).verifySample(10);
    }
}
