package com.eaio.audit.application;

import com.eaio.audit.domain.ChainHasher;
import com.eaio.audit.infrastructure.persistence.entity.AlertEntity;
import com.eaio.audit.infrastructure.persistence.entity.ArchiveEntity;
import com.eaio.audit.infrastructure.persistence.mapper.ArchiveMapper;
import com.eaio.audit.infrastructure.persistence.mapper.AuditAlertMapper;
import com.eaio.common.id.IdGenerator;
import com.eaio.platform.api.FileApi;
import com.eaio.platform.api.dto.FileDownloadCmd;
import java.io.ByteArrayInputStream;
import java.nio.charset.StandardCharsets;
import java.util.List;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.mockito.ArgumentCaptor;
import org.springframework.core.io.Resource;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

class AuditArchiveVerifyServiceTest {

    private ArchiveMapper archiveMapper;
    private FileApi fileApi;
    private AuditAlertMapper alertMapper;
    private IdGenerator idGenerator;
    private AuditArchiveVerifyService service;

    @BeforeEach
    void setUp() {
        archiveMapper = mock(ArchiveMapper.class);
        fileApi = mock(FileApi.class);
        alertMapper = mock(AuditAlertMapper.class);
        idGenerator = mock(IdGenerator.class);
        when(idGenerator.nextId()).thenReturn(9001L);
        service = new AuditArchiveVerifyService(archiveMapper, fileApi, alertMapper, idGenerator,
                AuditAlertNotificationService.disabled());
    }

    @Test
    void matchingChecksumAndRowCountPasses() throws Exception {
        String content = "{\"seq\":1}\n";
        ArchiveEntity archive = archive(1L, 100L, content, 1L);
        Resource fileResource = resource(content);
        when(archiveMapper.selectList(any())).thenReturn(List.of(archive));
        when(fileApi.download(any(FileDownloadCmd.class))).thenReturn(fileResource);

        AuditArchiveVerifyService.Result result = service.verifySample(10);

        assertThat(result.checked()).isEqualTo(1);
        assertThat(result.failed()).isZero();
        verify(alertMapper, never()).insertIfAbsent(any());
    }

    @Test
    void checksumMismatchRaisesCriticalAlert() throws Exception {
        String content = "{\"seq\":1}\n";
        ArchiveEntity archive = archive(2L, 101L, content, 1L);
        archive.setChecksum("deadbeef");
        Resource fileResource = resource(content);
        when(archiveMapper.selectList(any())).thenReturn(List.of(archive));
        when(fileApi.download(any(FileDownloadCmd.class))).thenReturn(fileResource);

        AuditArchiveVerifyService.Result result = service.verifySample(10);

        assertThat(result.failed()).isEqualTo(1);
        ArgumentCaptor<AlertEntity> captor = ArgumentCaptor.forClass(AlertEntity.class);
        verify(alertMapper).insertIfAbsent(captor.capture());
        AlertEntity alert = captor.getValue();
        assertThat(alert.getRuleCode()).isEqualTo("AUDIT_ARCHIVE_VERIFY_FAILED");
        assertThat(alert.getLevel()).isEqualTo(3);
        assertThat(alert.getAckStatus()).isEqualTo("OPEN");
        assertThat(alert.getSubjectKey()).isEqualTo("archive-obj-2");
    }

    @Test
    void rowCountMismatchFailsEvenWhenChecksumMatches() throws Exception {
        String content = "{\"seq\":1}\n{\"seq\":2}\n";
        ArchiveEntity archive = archive(3L, 102L, content, 1L);
        Resource fileResource = resource(content);
        when(archiveMapper.selectList(any())).thenReturn(List.of(archive));
        when(fileApi.download(any(FileDownloadCmd.class))).thenReturn(fileResource);

        AuditArchiveVerifyService.Result result = service.verifySample(10);

        assertThat(result.failed()).isEqualTo(1);
        verify(alertMapper).insertIfAbsent(any());
    }

    @Test
    void downloadFailureIsCountedAndAlertedWithoutPropagating() {
        ArchiveEntity archive = archive(4L, 103L, "{\"seq\":1}\n", 1L);
        when(archiveMapper.selectList(any())).thenReturn(List.of(archive));
        when(fileApi.download(any(FileDownloadCmd.class))).thenThrow(new RuntimeException("file missing"));

        AuditArchiveVerifyService.Result result = service.verifySample(10);

        assertThat(result.checked()).isEqualTo(1);
        assertThat(result.failed()).isEqualTo(1);
        verify(alertMapper).insertIfAbsent(any());
    }

    @Test
    void emptyArchiveListIsNoop() {
        when(archiveMapper.selectList(any())).thenReturn(List.of());

        AuditArchiveVerifyService.Result result = service.verifySample(10);

        assertThat(result.checked()).isZero();
        assertThat(result.failed()).isZero();
        verify(fileApi, never()).download(any());
    }

    private static ArchiveEntity archive(long id, long fileId, String content, long rowCount) {
        ArchiveEntity entity = new ArchiveEntity();
        entity.setId(id);
        entity.setChainKey("GLOBAL");
        entity.setFileId(fileId);
        entity.setObjectKey("archive-obj-" + id);
        entity.setRowCount(rowCount);
        entity.setStatus("ARCHIVED");
        entity.setChecksum(ChainHasher.sha256Hex(content));
        return entity;
    }

    private static Resource resource(String content) throws Exception {
        Resource resource = mock(Resource.class);
        when(resource.getInputStream()).thenReturn(
                new ByteArrayInputStream(content.getBytes(StandardCharsets.UTF_8)));
        return resource;
    }
}
