package com.eaio.portal.message;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyCollection;
import static org.mockito.ArgumentMatchers.anyLong;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

import java.time.Instant;
import java.util.List;

import com.eaio.audit.api.AuditApi;
import com.eaio.audit.api.dto.AuditEventCmd;
import com.eaio.common.api.PageResult;
import com.eaio.common.exception.BusinessException;
import com.eaio.common.id.IdGenerator;
import com.eaio.iam.api.UserApi;
import com.eaio.iam.api.dto.UserBriefDTO;
import com.eaio.portal.api.PortalErrorCode;
import com.eaio.portal.api.dto.MessageQuery;
import com.eaio.portal.api.dto.NotifySendCmd;
import com.eaio.portal.infrastructure.persistence.entity.MessageEntity;
import com.eaio.portal.infrastructure.persistence.entity.MessageRecipientEntity;
import com.eaio.portal.infrastructure.persistence.mapper.MessageMapper;
import com.eaio.portal.infrastructure.persistence.mapper.MessageRecipientMapper;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.ArgumentCaptor;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;
import org.springframework.security.authentication.TestingAuthenticationToken;
import org.springframework.security.core.context.SecurityContextHolder;

@ExtendWith(MockitoExtension.class)
class MessageServiceTest {

    @Mock
    private MessageMapper messageMapper;
    @Mock
    private MessageRecipientMapper recipientMapper;
    @Mock
    private UserApi userApi;
    @Mock
    private AuditApi auditApi;
    @Mock
    private IdGenerator idGenerator;

    private MessageService service;

    @BeforeEach
    void setUp() {
        service = new MessageService(messageMapper, recipientMapper, userApi, auditApi, idGenerator);
    }

    @AfterEach
    void tearDown() {
        SecurityContextHolder.clearContext();
    }

    private NotifySendCmd cmd() {
        return new NotifySendCmd("SYSTEM", "SITE", null, "标题", "正文内容", null,
                List.of(10L, 20L), List.of(10L), null, null, null, null, null, null, null);
    }

    private void stubUsers() {
        when(userApi.batchGet(anyCollection())).thenAnswer(invocation -> {
            List<Long> ids = List.copyOf(invocation.getArgument(0));
            return ids.stream().map(id -> new UserBriefDTO(id, "u" + id, "用户" + id, null, null)).toList();
        });
    }

    @Test
    void sendCreatesMessageRecipientsAndAuditWithoutBody() {
        stubUsers();
        when(idGenerator.nextId()).thenReturn(101L, 201L, 202L);

        long id = service.send(7L, "测试发送人", cmd(), null);

        assertThat(id).isEqualTo(101L);
        ArgumentCaptor<MessageEntity> messageCaptor = ArgumentCaptor.forClass(MessageEntity.class);
        verify(messageMapper).insert(messageCaptor.capture());
        assertThat(messageCaptor.getValue().getCategory()).isEqualTo("SYSTEM");
        assertThat(messageCaptor.getValue().getPriority()).isEqualTo("NORMAL");
        assertThat(messageCaptor.getValue().getSenderId()).isEqualTo(7L);
        ArgumentCaptor<MessageRecipientEntity> recipientCaptor = ArgumentCaptor.forClass(MessageRecipientEntity.class);
        verify(recipientMapper, org.mockito.Mockito.times(2)).insert(recipientCaptor.capture());
        assertThat(recipientCaptor.getAllValues()).extracting(MessageRecipientEntity::getUserId)
                .containsExactly(10L, 20L);
        assertThat(recipientCaptor.getAllValues()).extracting(MessageRecipientEntity::getMentioned)
                .containsExactly(true, false);
        ArgumentCaptor<AuditEventCmd> auditCaptor = ArgumentCaptor.forClass(AuditEventCmd.class);
        verify(auditApi).record(auditCaptor.capture());
        assertThat(auditCaptor.getValue().summary()).doesNotContain("正文内容");
        assertThat(auditCaptor.getValue().afterValue().toString()).doesNotContain("正文内容");
    }

    @Test
    void sendRejectsInvalidReceiversCategoryAndMentioned() {
        assertThatThrownBy(() -> service.send(new NotifySendCmd("UNKNOWN", "SITE", null, "标题", "正文", null,
                List.of(10L), null, null, null, null, null, null, null, null)))
                .isInstanceOf(BusinessException.class)
                .extracting(e -> ((BusinessException) e).getCode())
                .isEqualTo(PortalErrorCode.MESSAGE_CATEGORY_INVALID.getCode());
        assertThatThrownBy(() -> service.send(new NotifySendCmd("SYSTEM", "SITE", null, "标题", "正文", null,
                List.of(), null, null, null, null, null, null, null, null)))
                .isInstanceOf(BusinessException.class)
                .extracting(e -> ((BusinessException) e).getCode())
                .isEqualTo(PortalErrorCode.NOTIFY_RECEIVER_INVALID.getCode());
        assertThatThrownBy(() -> service.send(new NotifySendCmd("SYSTEM", "SITE", null, "标题", "正文", null,
                List.of(10L), List.of(99L), null, null, null, null, null, null, null)))
                .isInstanceOf(BusinessException.class)
                .extracting(e -> ((BusinessException) e).getCode())
                .isEqualTo(PortalErrorCode.NOTIFY_RECEIVER_INVALID.getCode());
        verify(messageMapper, never()).insert(any(MessageEntity.class));
    }

    @Test
    void sendWithExistingIdempotencyKeyReturnsExistingId() {
        stubUsers();
        MessageEntity existing = new MessageEntity();
        existing.setId(999L);
        when(messageMapper.selectOne(any())).thenReturn(existing);

        NotifySendCmd keyed = new NotifySendCmd("SYSTEM", "SITE", null, "标题", "正文内容", null,
                List.of(10L), null, null, null, null, null, null, "idem-1", null);
        long id = service.send(keyed);

        assertThat(id).isEqualTo(999L);
        verify(messageMapper, never()).insert(any(MessageEntity.class));
        verify(recipientMapper, never()).insert(any(MessageRecipientEntity.class));
    }

    @Test
    void getPageEscapesKeywordAndSummarizesContent() {
        MessagePageRow row = new MessagePageRow();
        row.setId(55L);
        row.setCategory("TODO");
        row.setTitle("标题");
        row.setContent("内容".repeat(200));
        row.setRead(false);
        row.setMentioned(true);
        when(recipientMapper.countVisiblePage(eq(10L), eq("TODO"), eq(Boolean.FALSE), any(), any()))
                .thenReturn(1L);
        when(recipientMapper.selectVisiblePage(eq(10L), eq("TODO"), eq(Boolean.FALSE), any(), any(), eq(100), eq(0L)))
                .thenReturn(List.of(row));

        PageResult<com.eaio.portal.api.dto.MessageDTO> page = service.getPage(10L,
                new MessageQuery("todo", "UNREAD", "50%_\\", 0, 999));

        assertThat(page.getTotal()).isEqualTo(1L);
        assertThat(page.getRecords()).hasSize(1);
        assertThat(page.getRecords().get(0).content()).hasSizeLessThanOrEqualTo(200);
        assertThat(page.getRecords().get(0).mentioned()).isTrue();
        ArgumentCaptor<String> keywordCaptor = ArgumentCaptor.forClass(String.class);
        verify(recipientMapper).countVisiblePage(eq(10L), eq("TODO"), eq(Boolean.FALSE),
                keywordCaptor.capture(), any());
        assertThat(keywordCaptor.getValue()).isEqualTo("%50\\%\\_\\\\%");
    }

    @Test
    void getRejectsOtherUsersAndExpiredMessages() {
        MessageEntity message = new MessageEntity();
        message.setId(55L);
        message.setExpireAt(Instant.now().minusSeconds(60));
        when(messageMapper.selectById(55L)).thenReturn(message);
        when(recipientMapper.selectVisibleOne(10L, 55L)).thenReturn(new MessagePageRow());

        assertThatThrownBy(() -> service.get(10L, 55L))
                .isInstanceOf(BusinessException.class)
                .extracting(e -> ((BusinessException) e).getCode())
                .isEqualTo(PortalErrorCode.MESSAGE_EXPIRED.getCode());

        when(recipientMapper.selectVisibleOne(10L, 56L)).thenReturn(null);
        when(messageMapper.selectById(56L)).thenReturn(message);
        assertThatThrownBy(() -> service.get(10L, 56L))
                .isInstanceOf(BusinessException.class)
                .extracting(e -> ((BusinessException) e).getCode())
                .isEqualTo(PortalErrorCode.MESSAGE_ACCESS_DENIED.getCode());
    }

    @Test
    void readAllAndUnreadCountUseVisibleMessages() {
        service.readAll(10L, "TODO");
        verify(recipientMapper).markAllRead(eq(10L), eq("TODO"), any());
        when(recipientMapper.selectUnreadCounts(eq(10L), any()))
                .thenReturn(List.of(new com.eaio.portal.api.dto.UnreadCountDTO("TODO", 3),
                        new com.eaio.portal.api.dto.UnreadCountDTO("SYSTEM", 2)));

        UnreadCountResult counts = service.getUnreadCount(10L);

        assertThat(counts.total()).isEqualTo(5L);
        assertThat(counts.categories()).hasSize(2);
    }

    @Test
    void receiptsRequireSenderOrPermissionAndResolveNames() {
        MessageEntity message = new MessageEntity();
        message.setId(77L);
        message.setSenderId(7L);
        when(messageMapper.selectById(77L)).thenReturn(message);

        SecurityContextHolder.getContext().setAuthentication(new TestingAuthenticationToken("u", "p", List.of()));
        assertThatThrownBy(() -> service.getReceipts(10L, 77L, 1, 20))
                .isInstanceOf(BusinessException.class)
                .extracting(e -> ((BusinessException) e).getCode())
                .isEqualTo(PortalErrorCode.MESSAGE_ACCESS_DENIED.getCode());

        MessageRecipientEntity recipient = new MessageRecipientEntity();
        recipient.setUserId(10L);
        recipient.setRead(true);
        recipient.setMentioned(false);
        when(recipientMapper.countReceipts(77L)).thenReturn(1L);
        when(recipientMapper.selectReceiptPage(77L, 20, 0)).thenReturn(List.of(recipient));
        when(userApi.batchGet(anyCollection())).thenReturn(List.of(new UserBriefDTO(10L, "u10", "用户10", null, null)));

        assertThat(service.getReceipts(7L, 77L, 1, 20).getRecords().get(0).userName()).isEqualTo("用户10");

        SecurityContextHolder.getContext().setAuthentication(new TestingAuthenticationToken("u", "p",
                List.of(new org.springframework.security.core.authority.SimpleGrantedAuthority(
                        "portal:message:receipt"))));
        assertThat(service.getReceipts(10L, 77L, 1, 20).getTotal()).isEqualTo(1L);
        verify(recipientMapper, org.mockito.Mockito.times(2)).selectReceiptPage(77L, 20, 0);
    }

    @Test
    void deleteSoftDeletesRecipientAndAudits() {
        MessagePageRow row = new MessagePageRow();
        row.setId(55L);
        when(recipientMapper.selectVisibleOne(10L, 55L)).thenReturn(row);
        when(messageMapper.selectById(55L)).thenReturn(null);

        service.delete(10L, 55L);

        verify(recipientMapper).softDelete(10L, 55L);
        verify(auditApi).record(any(AuditEventCmd.class));
        verify(recipientMapper, never()).markRead(anyLong(), anyLong(), any());
    }
}
