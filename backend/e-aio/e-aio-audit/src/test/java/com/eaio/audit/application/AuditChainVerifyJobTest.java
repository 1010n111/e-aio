package com.eaio.audit.application;

import com.eaio.audit.infrastructure.scheduler.AuditSchedulerLocker;
import com.eaio.platform.api.dto.JobContext;
import java.time.Duration;
import java.util.Map;
import java.util.Optional;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.doThrow;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

class AuditChainVerifyJobTest {

    private AuditJobSettings settings;
    private AuditSchedulerLocker locker;
    private AuditChainVerifyService verifyService;
    private AuditSchedulerLocker.LockHandle handle;
    private AuditChainVerifyJob job;

    @BeforeEach
    void setUp() {
        settings = mock(AuditJobSettings.class);
        locker = mock(AuditSchedulerLocker.class);
        verifyService = mock(AuditChainVerifyService.class);
        handle = mock(AuditSchedulerLocker.LockHandle.class);
        when(settings.chainVerifyEnabled()).thenReturn(true);
        job = new AuditChainVerifyJob(settings, locker, verifyService);
    }

    @Test
    void disabledJobDoesNotAcquireLockOrVerify() {
        when(settings.chainVerifyEnabled()).thenReturn(false);

        job.run();

        verify(locker, never()).tryLock(any(), any());
        verify(verifyService, never()).verifyAll();
    }

    @Test
    void skipsWhenMaintenanceLockHeldByAnotherInstance() {
        when(locker.tryLock(eq(AuditSchedulerLocker.CHAIN_MAINTENANCE_LOCK), any(Duration.class)))
                .thenReturn(Optional.empty());

        job.run();

        verify(verifyService, never()).verifyAll();
    }

    @Test
    void verifiesAndReleasesLockWhenAcquired() {
        when(locker.tryLock(eq(AuditSchedulerLocker.CHAIN_MAINTENANCE_LOCK), any(Duration.class)))
                .thenReturn(Optional.of(handle));

        job.run();

        verify(verifyService).verifyAll();
        verify(handle).release();
    }

    @Test
    void releasesLockWhenVerifyThrows() {
        when(locker.tryLock(any(), any(Duration.class))).thenReturn(Optional.of(handle));
        doThrow(new IllegalStateException("boom")).when(verifyService).verifyAll();

        assertThatThrownBy(job::run).isInstanceOf(IllegalStateException.class);
        verify(handle).release();
    }

    @Test
    void jobHandlerCodeAndExecutionMatchScheduledRun() {
        assertThat(job.code()).isEqualTo(AuditChainVerifyJob.CODE);
        when(locker.tryLock(any(), any(Duration.class))).thenReturn(Optional.of(handle));

        job.execute(new JobContext(AuditChainVerifyJob.CODE, Map.of(), 1L, 0, null, null));

        verify(verifyService).verifyAll();
    }
}
