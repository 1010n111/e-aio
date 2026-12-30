package com.eaio.oa.doc;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyInt;
import static org.mockito.ArgumentMatchers.anyLong;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.doThrow;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.times;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.mockito.ArgumentCaptor;

import com.eaio.common.exception.BusinessException;
import com.eaio.common.id.IdGenerator;
import com.eaio.oa.api.OaErrorCode;
import com.eaio.oa.api.events.DocUploadedEvent;
import com.eaio.oa.event.OutboxAppender;
import com.eaio.oa.support.OaProperties;
import org.springframework.dao.DuplicateKeyException;

class DocVersionServiceTest {

    private DocMapper docMapper;
    private DocVersionMapper versionMapper;
    private OutboxAppender outboxAppender;
    private IdGenerator idGenerator;
    private OaProperties properties;
    private DocVersionService service;

    @BeforeEach
    void setUp() {
        docMapper = mock(DocMapper.class);
        versionMapper = mock(DocVersionMapper.class);
        outboxAppender = mock(OutboxAppender.class);
        idGenerator = mock(IdGenerator.class);
        properties = new OaProperties();
        service = new DocVersionService(docMapper, versionMapper, outboxAppender, idGenerator, properties);
        Doc doc = doc();
        when(docMapper.selectById(1L)).thenReturn(doc);
        when(versionMapper.selectMaxVersionNo(1L)).thenReturn(0);
        when(versionMapper.selectCount(any())).thenReturn(1L);
        when(docMapper.updateById(any(Doc.class))).thenReturn(1);
        when(idGenerator.nextId()).thenReturn(100L);
    }

    @Test
    void firstVersionUsesVersionNoOneAndWritesOutbox() {
        DocVersion saved = service.appendVersion(doc(), 500L, 128L, "sha-1", null, 100L, 1L, "合同.pdf");

        assertThat(saved.getVersionNo()).isOne();
        assertThat(saved.getFileId()).isEqualTo(500L);
        assertThat(saved.getUploadedBy()).isEqualTo(100L);
        ArgumentCaptor<DocVersion> versionCaptor = ArgumentCaptor.forClass(DocVersion.class);
        verify(versionMapper).insert(versionCaptor.capture());
        assertThat(versionCaptor.getValue().getVersionNo()).isOne();

        ArgumentCaptor<DocUploadedEvent> eventCaptor = ArgumentCaptor.forClass(DocUploadedEvent.class);
        verify(outboxAppender).append(eventCaptor.capture());
        DocUploadedEvent event = eventCaptor.getValue();
        assertThat(event.docId()).isEqualTo(1L);
        assertThat(event.fileId()).isEqualTo(500L);
        assertThat(event.versionNo()).isOne();
        assertThat(event.name()).isEqualTo("合同.pdf");
        assertThat(event.uploadedBy()).isEqualTo(100L);
        assertThat(event.eventId()).isNotBlank();
        assertThat(event.occurredAt()).isNotNull();
    }

    @Test
    void versionNoIncrementsFromMax() {
        when(versionMapper.selectMaxVersionNo(1L)).thenReturn(4);

        DocVersion saved = service.appendVersion(doc(), 501L, 1L, null, "更新", 100L, 1L, "a.txt");

        assertThat(saved.getVersionNo()).isEqualTo(5);
    }

    @Test
    void optimisticLockConflictRetriesOnceAndDiscardsOrphanVersion() {
        when(idGenerator.nextId()).thenReturn(100L, 101L);
        when(docMapper.updateById(any(Doc.class))).thenReturn(0, 1);

        DocVersion saved = service.appendVersion(doc(), 500L, 1L, null, null, 100L, 1L, "a.txt");

        assertThat(saved.getId()).isEqualTo(101L);
        verify(versionMapper, times(2)).insert(any(DocVersion.class));
        verify(versionMapper).deleteById(100L);
        verify(docMapper, times(2)).updateById(any(Doc.class));
        verify(outboxAppender, times(1)).append(any(DocUploadedEvent.class));
    }

    @Test
    void uniqueVersionNoConflictRetriesOnce() {
        when(idGenerator.nextId()).thenReturn(100L, 101L);
        doThrow(new DuplicateKeyException("uk")).doReturn(1).when(versionMapper).insert(any(DocVersion.class));

        DocVersion saved = service.appendVersion(doc(), 500L, 1L, null, null, 100L, 1L, "a.txt");

        assertThat(saved.getId()).isEqualTo(101L);
        verify(versionMapper, times(2)).insert(any(DocVersion.class));
        verify(outboxAppender).append(any(DocUploadedEvent.class));
    }

    @Test
    void conflictAfterTwoAttemptsThrows26043WithoutOutbox() {
        when(docMapper.updateById(any(Doc.class))).thenReturn(0);

        assertThatThrownBy(() -> service.appendVersion(doc(), 500L, 1L, null, null, 100L, 1L, "a.txt"))
                .isInstanceOf(BusinessException.class)
                .extracting("code").isEqualTo(OaErrorCode.DOC_VERSION_CONFLICT.getCode());
        verify(outboxAppender, never()).append(any());
    }

    @Test
    void trimsOldestVersionsBeyondConfiguredLimit() {
        when(versionMapper.selectCount(any())).thenReturn(51L);

        service.appendVersion(doc(), 500L, 1L, null, null, 100L, 1L, "a.txt");

        verify(versionMapper).deleteOldestBeyond(eq(1L), eq(50));
    }

    @Test
    void restoreCreatesNewVersionPointingAtTargetFile() {
        DocVersion target = new DocVersion();
        target.setId(900L);
        target.setDocId(1L);
        target.setVersionNo(2);
        target.setFileId(777L);
        target.setSize(99L);
        target.setChecksum("sha-old");

        DocVersion restored = service.restoreVersion(doc(), target, 100L, 1L);

        assertThat(restored.getFileId()).isEqualTo(777L);
        assertThat(restored.getComment()).isEqualTo("恢复自 v2");
        ArgumentCaptor<DocVersion> captor = ArgumentCaptor.forClass(DocVersion.class);
        verify(versionMapper).insert(captor.capture());
        assertThat(captor.getValue().getFileId()).isEqualTo(777L);
        assertThat(captor.getValue().getComment()).isEqualTo("恢复自 v2");
    }

    @Test
    void keepsVersionsWhenBelowLimit() {
        when(versionMapper.selectCount(any())).thenReturn(50L);

        service.appendVersion(doc(), 500L, 1L, null, null, 100L, 1L, "a.txt");

        verify(versionMapper, never()).deleteOldestBeyond(anyLong(), anyInt());
    }

    private static Doc doc() {
        Doc doc = new Doc();
        doc.setId(1L);
        doc.setName("合同.pdf");
        doc.setOwnerId(100L);
        doc.setOrgId(1L);
        doc.setVersion(0);
        return doc;
    }
}
