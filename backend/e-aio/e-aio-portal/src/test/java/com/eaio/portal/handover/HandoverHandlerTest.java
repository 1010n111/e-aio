package com.eaio.portal.handover;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.verifyNoInteractions;
import static org.mockito.Mockito.when;

import java.time.Duration;
import java.time.Instant;

import com.eaio.audit.api.AuditAction;
import com.eaio.audit.api.AuditResult;
import com.eaio.audit.api.AuditApi;
import com.eaio.audit.api.dto.AuditEventCmd;
import com.eaio.common.id.IdGenerator;
import com.eaio.iam.api.events.OrgLifecycleChangedEvent;
import com.eaio.oa.api.TodoApi;
import com.eaio.oa.api.dto.ExternalTodoCmd;
import com.eaio.portal.infrastructure.persistence.entity.EventConsumeRecordEntity;
import com.eaio.portal.infrastructure.persistence.mapper.EventConsumeRecordMapper;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.mockito.ArgumentCaptor;

class HandoverHandlerTest {

    private EventConsumeRecordMapper consumeRecordMapper;
    private TodoApi todoApi;
    private AuditApi auditApi;
    private IdGenerator idGenerator;
    private HandoverProperties properties;
    private HandoverTodoHandler handler;

    @BeforeEach
    void setUp() {
        consumeRecordMapper = mock(EventConsumeRecordMapper.class);
        todoApi = mock(TodoApi.class);
        auditApi = mock(AuditApi.class);
        idGenerator = mock(IdGenerator.class);
        properties = new HandoverProperties();
        properties.setDueDays(7);
        handler = new HandoverTodoHandler(consumeRecordMapper, todoApi, auditApi, idGenerator, properties);

        when(idGenerator.nextId()).thenReturn(1001L);
        when(consumeRecordMapper.insertIgnore(any(EventConsumeRecordEntity.class))).thenReturn(1);
        when(todoApi.createExternal(any(ExternalTodoCmd.class))).thenReturn(2002L);
    }

    @Test
    @DisplayName("非目标状态事件跳过：不写消费记录、不建待办、不写审计")
    void skipsNonTargetState() {
        handler.handle(event("evt-active", "PENDING", "ACTIVE", 3, 77L));

        verify(consumeRecordMapper, never()).insertIgnore(any(EventConsumeRecordEntity.class));
        verifyNoInteractions(todoApi);
        verifyNoInteractions(auditApi);
    }

    @Test
    @DisplayName("affectedUserCount=0 事件跳过：不写消费记录、不建待办")
    void skipsZeroAffectedUsers() {
        handler.handle(event("evt-zero", "ACTIVE", "DEREGISTERED", 0, 77L));

        verify(consumeRecordMapper, never()).insertIgnore(any(EventConsumeRecordEntity.class));
        verifyNoInteractions(todoApi);
        verifyNoInteractions(auditApi);
    }

    @Test
    @DisplayName("operatorId 缺失或为 0 的非法载荷按 27020 跳过：不写消费记录、不建待办")
    void skipsInvalidOperator() {
        handler.handle(event("evt-op-zero", "ACTIVE", "DEREGISTERED", 3, 0L));
        handler.handle(event("evt-op-null", "ACTIVE", "ARCHIVED", 3, null));

        verify(consumeRecordMapper, never()).insertIgnore(any(EventConsumeRecordEntity.class));
        verifyNoInteractions(todoApi);
        verifyNoInteractions(auditApi);
    }

    @Test
    @DisplayName("ARCHIVED 目标状态同样生成交接待办")
    void acceptsArchivedState() {
        handler.handle(event("evt-archived", "DEREGISTERED", "ARCHIVED", 2, 77L));

        verify(consumeRecordMapper).insertIgnore(any(EventConsumeRecordEntity.class));
        verify(todoApi).createExternal(any(ExternalTodoCmd.class));
    }

    @Test
    @DisplayName("合法事件先写幂等记录，再按冻结参数创建 HIGH 交接待办且 dueAt=now+7d，成功写审计")
    void createsRecordTodoAndAuditWithExpectedParameters() {
        Instant before = Instant.now();
        OrgLifecycleChangedEvent event = new OrgLifecycleChangedEvent("evt-1", Instant.now(), 9001L,
                "ACTIVE", "DEREGISTERED", "组织注销原因", 3, 888L, 77L);

        handler.handle(event);
        Instant after = Instant.now();

        ArgumentCaptor<EventConsumeRecordEntity> recordCaptor =
                ArgumentCaptor.forClass(EventConsumeRecordEntity.class);
        verify(consumeRecordMapper).insertIgnore(recordCaptor.capture());
        EventConsumeRecordEntity record = recordCaptor.getValue();
        assertThat(record.getId()).isEqualTo(1001L);
        assertThat(record.getEventId()).isEqualTo("evt-1");
        assertThat(record.getConsumer()).isEqualTo("portal-handover");
        assertThat(record.getBusinessId()).isEqualTo("9001");
        assertThat(record.getConsumedAt()).isNotNull();

        ArgumentCaptor<ExternalTodoCmd> todoCaptor = ArgumentCaptor.forClass(ExternalTodoCmd.class);
        verify(todoApi).createExternal(todoCaptor.capture());
        ExternalTodoCmd cmd = todoCaptor.getValue();
        assertThat(cmd.userId()).isEqualTo(77L);
        assertThat(cmd.sourceType()).isEqualTo("PORTAL_HANDOVER");
        assertThat(cmd.sourceId()).isEqualTo("org:9001:evt-1");
        assertThat(cmd.title()).isEqualTo("组织交接待办：节点 9001（3 人待交接）");
        assertThat(cmd.link()).isEqualTo("/oa/todo?sourceType=PORTAL_HANDOVER");
        assertThat(cmd.bizType()).isEqualTo("ORG_HANDOVER");
        assertThat(cmd.bizId()).isEqualTo(9001L);
        assertThat(cmd.priority()).isEqualTo("HIGH");
        assertThat(cmd.content())
                .contains("ACTIVE")
                .contains("DEREGISTERED")
                .contains("组织注销原因")
                .contains("888");
        assertThat(cmd.dueAt())
                .isAfterOrEqualTo(before.plus(Duration.ofDays(7)).minusSeconds(5))
                .isBeforeOrEqualTo(after.plus(Duration.ofDays(7)).plusSeconds(5));

        ArgumentCaptor<AuditEventCmd> auditCaptor = ArgumentCaptor.forClass(AuditEventCmd.class);
        verify(auditApi).record(auditCaptor.capture());
        AuditEventCmd audit = auditCaptor.getValue();
        assertThat(audit.module()).isEqualTo("portal");
        assertThat(audit.action()).isEqualTo(AuditAction.CREATE);
        assertThat(audit.objectType()).isEqualTo("PORTAL_HANDOVER_TODO");
        assertThat(audit.objectId()).isEqualTo("evt-1");
        assertThat(audit.chainKey()).isEqualTo("portal_handover:org:9001");
        assertThat(audit.operatorId()).isEqualTo(77L);
        assertThat(audit.result()).isEqualTo(AuditResult.SUCCESS);
        assertThat(audit.afterValue()).containsEntry("sourceId", "org:9001:evt-1");
        assertThat(audit.afterValue()).containsEntry("todoId", 2002L);
    }

    @Test
    @DisplayName("幂等记录唯一键冲突（insertIgnore=0）时直接返回，不再建待办或写审计")
    void duplicateEventSkippedWhenRecordConflicts() {
        when(consumeRecordMapper.insertIgnore(any(EventConsumeRecordEntity.class))).thenReturn(0);

        handler.handle(event("evt-dup", "ACTIVE", "DEREGISTERED", 3, 77L));

        verify(todoApi, never()).createExternal(any(ExternalTodoCmd.class));
        verify(auditApi, never()).record(any(AuditEventCmd.class));
    }

    @Test
    @DisplayName("TodoApi 异常向上抛出且不写审计，由事务回滚消费记录后供重投")
    void todoFailurePropagatesWithoutAudit() {
        when(todoApi.createExternal(any(ExternalTodoCmd.class)))
                .thenThrow(new IllegalStateException("oa todo unavailable"));

        assertThatThrownBy(() -> handler.handle(event("evt-fail", "ACTIVE", "DEREGISTERED", 3, 77L)))
                .isInstanceOf(IllegalStateException.class)
                .hasMessage("oa todo unavailable");
        verify(consumeRecordMapper).insertIgnore(any(EventConsumeRecordEntity.class));
        verify(auditApi, never()).record(any(AuditEventCmd.class));
    }

    @Test
    @DisplayName("eventId 缺失的非法载荷按 27020 跳过")
    void skipsMissingEventId() {
        handler.handle(event(" ", "ACTIVE", "DEREGISTERED", 3, 77L));

        verify(consumeRecordMapper, never()).insertIgnore(any(EventConsumeRecordEntity.class));
        verifyNoInteractions(todoApi);
    }

    private OrgLifecycleChangedEvent event(String eventId, String fromState, String toState,
            int affectedUserCount, Long operatorId) {
        return new OrgLifecycleChangedEvent(eventId, Instant.now(), 9001L, fromState, toState,
                "组织注销原因", affectedUserCount, 888L, operatorId);
    }
}
