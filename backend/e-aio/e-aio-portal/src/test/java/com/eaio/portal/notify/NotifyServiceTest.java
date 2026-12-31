package com.eaio.portal.notify;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

import java.util.List;
import java.util.Map;
import java.util.Optional;

import com.baomidou.mybatisplus.core.conditions.query.LambdaQueryWrapper;
import com.eaio.audit.api.AuditApi;
import com.eaio.audit.api.dto.AuditEventCmd;
import com.eaio.common.api.PageResult;
import com.eaio.common.exception.BusinessException;
import com.eaio.common.id.IdGenerator;
import com.eaio.iam.api.UserApi;
import com.eaio.iam.api.dto.UserDTO;
import com.eaio.platform.api.NotifyTemplateApi;
import com.eaio.portal.api.PortalErrorCode;
import com.eaio.portal.api.dto.NotifySendCmd;
import com.eaio.portal.api.dto.NotifyTaskDTO;
import com.eaio.portal.api.dto.NotifyTaskQuery;
import com.eaio.portal.infrastructure.persistence.entity.NotifyTaskEntity;
import com.eaio.portal.infrastructure.persistence.mapper.NotifyTaskMapper;
import com.eaio.portal.message.MessageService;
import com.eaio.portal.support.PortalProperties;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.ArgumentCaptor;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;

@ExtendWith(MockitoExtension.class)
class NotifyServiceTest {

    @Mock
    private NotifyTaskMapper taskMapper;
    @Mock
    private MessageService messageService;
    @Mock
    private NotifyTemplateApi templateApi;
    @Mock
    private UserApi userApi;
    @Mock
    private AuditApi auditApi;
    @Mock
    private IdGenerator idGenerator;

    private PortalProperties properties;
    private NotifyServiceImpl service;

    @BeforeEach
    void setUp() {
        properties = new PortalProperties();
        service = new NotifyServiceImpl(taskMapper, messageService, templateApi, userApi,
                auditApi, idGenerator, properties);
    }

    private NotifySendCmd cmd(String channel, String key) {
        return new NotifySendCmd("SYSTEM", channel, null, "标题", "正文内容", null,
                List.of(10L), null, null, null, null, null, null, key, null);
    }

    @Test
    void rejectsUnsupportedChannel() {
        assertThatThrownBy(() -> service.send(cmd("TELEGRAM", "key-1")))
                .isInstanceOf(BusinessException.class)
                .extracting(e -> ((BusinessException) e).getCode())
                .isEqualTo(PortalErrorCode.NOTIFY_CHANNEL_UNSUPPORTED.getCode());
    }

    @Test
    void siteDelegatesToMessageService() {
        when(messageService.send(any())).thenReturn(99L);
        assertThat(service.send(cmd("SITE", null))).isEqualTo(99L);
        verify(taskMapper, never()).insert(any(NotifyTaskEntity.class));
    }

    @Test
    void rejectsMissingIdempotencyKeyAndReturnsExistingTaskOnHit() {
        assertThatThrownBy(() -> service.send(cmd("EMAIL", null)))
                .isInstanceOf(BusinessException.class)
                .extracting(e -> ((BusinessException) e).getCode())
                .isEqualTo(PortalErrorCode.NOTIFY_IDEMPOTENCY_REQUIRED.getCode());
        NotifyTaskEntity existing = new NotifyTaskEntity();
        existing.setId(77L);
        existing.setIdempotencyKey("key-1");
        when(taskMapper.selectOne(any(LambdaQueryWrapper.class))).thenReturn(existing);
        assertThat(service.send(cmd("EMAIL", "key-1"))).isEqualTo(77L);
        verify(taskMapper, never()).insert(any(NotifyTaskEntity.class));
    }

    @Test
    void rendersTemplateAndRejectsMissingTemplateWithoutTask() {
        when(templateApi.render("T_ONE", Map.of("name", "a")))
                .thenReturn(new NotifyTemplateApi.RenderedTemplate("模板标题", "模板正文"));
        NotifySendCmd cmd = new NotifySendCmd("SYSTEM", "EMAIL", "T_ONE", null, null,
                Map.of("name", "a"), List.of(10L), null, "a@x.com", null, null, null, null, "key-t", null);
        when(idGenerator.nextId()).thenReturn(1L);
        service.send(cmd);
        ArgumentCaptor<NotifyTaskEntity> captor = ArgumentCaptor.forClass(NotifyTaskEntity.class);
        verify(taskMapper).insert(captor.capture());
        assertThat(captor.getValue().getTitle()).isEqualTo("模板标题");
        assertThat(captor.getValue().getContent()).isEqualTo("模板正文");

        when(templateApi.render("T_MISS", Map.of())).thenThrow(new BusinessException(25001, "missing"));
        NotifySendCmd missing = new NotifySendCmd("SYSTEM", "EMAIL", "T_MISS", "t", "c",
                null, List.of(10L), null, "a@x.com", null, null, null, null, "key-t2", null);
        assertThatThrownBy(() -> service.send(missing))
                .isInstanceOf(BusinessException.class)
                .extracting(e -> ((BusinessException) e).getCode())
                .isEqualTo(PortalErrorCode.NOTIFY_TEMPLATE_MISSING.getCode());
    }

    @Test
    void rejectsTooLongContent() {
        assertThatThrownBy(() -> service.send(new NotifySendCmd("SYSTEM", "EMAIL", null, "标题",
                "x".repeat(4097), null, List.of(10L), null, "a@x.com", null, null, null, null, "key-l", null)))
                .isInstanceOf(BusinessException.class)
                .extracting(e -> ((BusinessException) e).getCode())
                .isEqualTo(PortalErrorCode.NOTIFY_CONTENT_INVALID.getCode());
    }

    @Test
    void resolvesEmailAndSmsAddressesFromUsers() {
        when(idGenerator.nextId()).thenReturn(1L, 2L);
        when(userApi.get(10L)).thenReturn(Optional.of(new UserDTO(10L, "u10", null, null,
                "13800000000", "a@x.com", null, null, false, false, null, null, null, null, null)));
        service.send(cmd("EMAIL", "key-e"));
        service.send(cmd("SMS", "key-s"));
        ArgumentCaptor<NotifyTaskEntity> captor = ArgumentCaptor.forClass(NotifyTaskEntity.class);
        verify(taskMapper, org.mockito.Mockito.times(2)).insert(captor.capture());
        assertThat(captor.getAllValues()).extracting(NotifyTaskEntity::getReceiverAddress)
                .containsExactly("a@x.com", "13800000000");
    }

    @Test
    void explicitAddressWinsAndWebhookUsesConfig() {
        properties.getNotify().getWecom().setWebhookUrl("https://hook.example/wecom");
        when(idGenerator.nextId()).thenReturn(1L, 2L);
        service.send(new NotifySendCmd("SYSTEM", "EMAIL", null, "标题", "正文", null,
                List.of(10L), null, "explicit@x.com", null, null, null, null, "key-x", null));
        service.send(cmd("WECOM", "key-w"));
        ArgumentCaptor<NotifyTaskEntity> captor = ArgumentCaptor.forClass(NotifyTaskEntity.class);
        verify(taskMapper, org.mockito.Mockito.times(2)).insert(captor.capture());
        assertThat(captor.getAllValues()).extracting(NotifyTaskEntity::getReceiverAddress)
                .containsExactly("explicit@x.com", "https://hook.example/wecom");
    }

    @Test
    void missingAddressCreatesSkippedTaskWithAuditAndNoBody() {
        when(idGenerator.nextId()).thenReturn(1L);
        when(userApi.get(10L)).thenReturn(Optional.of(new UserDTO(10L, "u10", null, null,
                null, null, null, null, false, false, null, null, null, null, null)));
        service.send(cmd("EMAIL", "key-na"));
        ArgumentCaptor<NotifyTaskEntity> captor = ArgumentCaptor.forClass(NotifyTaskEntity.class);
        verify(taskMapper).insert(captor.capture());
        assertThat(captor.getValue().getStatus()).isEqualTo("SKIPPED");
        assertThat(captor.getValue().getLastError()).isEqualTo("NO_ADDRESS");
        ArgumentCaptor<AuditEventCmd> audit = ArgumentCaptor.forClass(AuditEventCmd.class);
        verify(auditApi).record(audit.capture());
        assertThat(audit.getValue().afterValue().toString()).doesNotContain("正文内容", "a@x.com");
    }

    @Test
    void enqueueRejectsSiteAndBatchExpandsUsers() {
        assertThatThrownBy(() -> service.enqueue(cmd("SITE", "key-en")))
                .isInstanceOf(BusinessException.class)
                .extracting(e -> ((BusinessException) e).getCode())
                .isEqualTo(PortalErrorCode.NOTIFY_CHANNEL_UNSUPPORTED.getCode());
        when(idGenerator.nextId()).thenReturn(1L, 2L);
        List<Long> ids = service.sendBatch(new com.eaio.portal.api.dto.NotifyBatchCmd(
                cmd("EMAIL", "key-b"), List.of(10L, 20L)));
        assertThat(ids).containsExactly(1L, 2L);
        ArgumentCaptor<NotifyTaskEntity> captor = ArgumentCaptor.forClass(NotifyTaskEntity.class);
        verify(taskMapper, org.mockito.Mockito.times(2)).insert(captor.capture());
        assertThat(captor.getAllValues()).extracting(NotifyTaskEntity::getIdempotencyKey)
                .containsExactly("key-b:10", "key-b:20");
    }

    @Test
    void pageMasksAddressesAndRetryEnforcesStatus() {
        NotifyTaskEntity email = new NotifyTaskEntity();
        email.setId(1L);
        email.setChannel("EMAIL");
        email.setStatus("SENT");
        email.setTitle("标题");
        email.setReceiverAddress("alice@example.com");
        email.setAttempts(0);
        email.setMaxAttempts(3);
        NotifyTaskEntity sms = new NotifyTaskEntity();
        sms.setId(2L);
        sms.setChannel("SMS");
        sms.setStatus("FAILED");
        sms.setTitle("标题2");
        sms.setReceiverAddress("13800000000");
        sms.setAttempts(3);
        sms.setMaxAttempts(3);
        when(taskMapper.selectPageRows("EMAIL", null, 20, 0)).thenReturn(List.of(email));
        when(taskMapper.countPage("EMAIL", null)).thenReturn(1L);
        PageResult<NotifyTaskDTO> page = service.getTaskPage(new NotifyTaskQuery("EMAIL", null, 1, 20));
        assertThat(page.getRecords().getFirst().receiverAddressMasked()).isEqualTo("a****@example.com");
        when(taskMapper.selectById(1L)).thenReturn(email);
        assertThatThrownBy(() -> service.retry(1L))
                .isInstanceOf(BusinessException.class)
                .extracting(e -> ((BusinessException) e).getCode())
                .isEqualTo(PortalErrorCode.NOTIFY_TASK_STATUS_INVALID.getCode());
        when(taskMapper.selectById(999L)).thenReturn(null);
        assertThatThrownBy(() -> service.retry(999L))
                .isInstanceOf(BusinessException.class)
                .extracting(e -> ((BusinessException) e).getCode())
                .isEqualTo(PortalErrorCode.NOTIFY_TASK_NOT_FOUND.getCode());
        when(taskMapper.selectById(2L)).thenReturn(sms);
        when(taskMapper.retryFailed(eq(2L), any())).thenReturn(1);
        service.retry(2L);
        verify(taskMapper).retryFailed(org.mockito.ArgumentMatchers.eq(2L), any());
    }
}
