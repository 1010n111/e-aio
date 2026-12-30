package com.eaio.audit.application;

import com.eaio.audit.infrastructure.persistence.mapper.ArchiveMapper;
import com.eaio.audit.infrastructure.persistence.mapper.AuditEventMapper;
import com.eaio.audit.infrastructure.persistence.mapper.ChainRootMapper;
import com.eaio.audit.infrastructure.scheduler.AuditSchedulerLocker;
import com.eaio.common.id.IdGenerator;
import com.eaio.platform.api.FileApi;
import java.time.Duration;
import java.util.List;
import java.util.Optional;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.jdbc.core.JdbcTemplate;

import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyString;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

class AuditArchiveServiceLockTest {

    private ArchiveMapper archiveMapper;
    private AuditEventMapper eventMapper;
    private ChainRootMapper rootMapper;
    private AuditChainService chainService;
    private AuditRecorder recorder;
    private FileApi fileApi;
    private JdbcTemplate jdbc;
    private IdGenerator idGenerator;
    private AuditJobSettings settings;
    private AuditSchedulerLocker locker;
    private AuditSchedulerLocker.LockHandle archiveHandle;
    private AuditSchedulerLocker.LockHandle maintenanceHandle;
    private AuditArchiveService service;

    @BeforeEach
    void setUp() {
        archiveMapper = mock(ArchiveMapper.class);
        eventMapper = mock(AuditEventMapper.class);
        rootMapper = mock(ChainRootMapper.class);
        chainService = mock(AuditChainService.class);
        recorder = mock(AuditRecorder.class);
        fileApi = mock(FileApi.class);
        jdbc = mock(JdbcTemplate.class);
        idGenerator = mock(IdGenerator.class);
        settings = mock(AuditJobSettings.class);
        locker = mock(AuditSchedulerLocker.class);
        archiveHandle = mock(AuditSchedulerLocker.LockHandle.class);
        maintenanceHandle = mock(AuditSchedulerLocker.LockHandle.class);
        when(settings.archiveEnabled()).thenReturn(true);
        service = new AuditArchiveService(archiveMapper, eventMapper, rootMapper, chainService, recorder,
                fileApi, jdbc, idGenerator, settings, locker);
    }

    @Test
    void disabledByParamSkipsLocksAndPartitionScan() {
        when(settings.archiveEnabled()).thenReturn(false);

        service.archiveEligible();

        verify(locker, never()).tryLock(anyString(), any(Duration.class));
        verify(jdbc, never()).queryForList(anyString(), eq(String.class));
    }

    @Test
    void skipsWhenArchiveLockHeld() {
        when(locker.tryLock(eq(AuditSchedulerLocker.ARCHIVE_LOCK), any(Duration.class)))
                .thenReturn(Optional.empty());

        service.archiveEligible();

        verify(jdbc, never()).queryForList(anyString(), eq(String.class));
        verify(locker, never()).tryLock(eq(AuditSchedulerLocker.CHAIN_MAINTENANCE_LOCK), any(Duration.class));
    }

    @Test
    void skipsWhenSharedMaintenanceLockHeldAndReleasesArchiveLock() {
        when(locker.tryLock(eq(AuditSchedulerLocker.ARCHIVE_LOCK), any(Duration.class)))
                .thenReturn(Optional.of(archiveHandle));
        when(locker.tryLock(eq(AuditSchedulerLocker.CHAIN_MAINTENANCE_LOCK), any(Duration.class)))
                .thenReturn(Optional.empty());

        service.archiveEligible();

        verify(jdbc, never()).queryForList(anyString(), eq(String.class));
        verify(archiveHandle).release();
        verify(maintenanceHandle, never()).release();
    }

    @Test
    void scansPartitionsAndReleasesBothLocksWhenAcquired() {
        when(locker.tryLock(eq(AuditSchedulerLocker.ARCHIVE_LOCK), any(Duration.class)))
                .thenReturn(Optional.of(archiveHandle));
        when(locker.tryLock(eq(AuditSchedulerLocker.CHAIN_MAINTENANCE_LOCK), any(Duration.class)))
                .thenReturn(Optional.of(maintenanceHandle));
        when(jdbc.queryForList(anyString(), eq(String.class))).thenReturn(List.of());

        service.archiveEligible();

        verify(jdbc).queryForList(anyString(), eq(String.class));
        verify(maintenanceHandle).release();
        verify(archiveHandle).release();
    }

    @Test
    void sharedMaintenanceLockNameIsStableContract() {
        org.assertj.core.api.Assertions.assertThat(AuditSchedulerLocker.CHAIN_MAINTENANCE_LOCK)
                .isEqualTo("audit:chain:maintenance");
        org.assertj.core.api.Assertions.assertThat(AuditSchedulerLocker.ARCHIVE_LOCK)
                .isEqualTo("audit:archive");
    }
}
