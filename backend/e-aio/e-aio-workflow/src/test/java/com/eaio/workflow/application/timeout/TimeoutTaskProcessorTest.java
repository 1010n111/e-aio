package com.eaio.workflow.application.timeout;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyList;
import static org.mockito.ArgumentMatchers.anyLong;
import static org.mockito.ArgumentMatchers.anyMap;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.ArgumentMatchers.isNull;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

import java.time.Duration;
import java.time.Instant;
import java.util.List;
import java.util.Map;
import java.util.Optional;

import com.eaio.common.exception.BusinessException;
import com.eaio.iam.api.DirectoryApi;
import com.eaio.iam.api.OrgApi;
import com.eaio.iam.api.SoDCheckApi;
import com.eaio.iam.api.UserApi;
import com.eaio.iam.api.dto.OrgNodeDTO;
import com.eaio.iam.api.dto.SoDCheckResultDTO;
import com.eaio.iam.api.dto.UserDTO;
import com.eaio.platform.api.NoticeApi;
import com.eaio.platform.api.dto.NoticePublishCmd;
import com.eaio.workflow.api.WorkflowErrorCode;
import com.eaio.workflow.application.instance.CrossOrgGrantManager;
import com.eaio.workflow.application.instance.WorkflowActionRecorder;
import com.eaio.workflow.domain.definition.ProcessDefinition;
import com.eaio.workflow.domain.definition.ProcessNode;
import com.eaio.workflow.domain.instance.ProcessInstance;
import com.eaio.workflow.domain.instance.ProcessTask;
import com.eaio.workflow.infrastructure.persistence.mapper.ProcessDefinitionMapper;
import com.eaio.workflow.infrastructure.persistence.mapper.ProcessInstanceMapper;
import com.eaio.workflow.infrastructure.persistence.mapper.ProcessNodeMapper;
import com.eaio.workflow.infrastructure.persistence.mapper.ProcessTaskMapper;
import org.flowable.engine.ProcessEngine;
import org.flowable.engine.TaskService;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.mockito.ArgumentCaptor;
import org.springframework.beans.factory.ObjectProvider;

class TimeoutTaskProcessorTest {

    private static final Instant NOW = Instant.parse("2026-03-01T10:00:00Z");
    private static final long INSTANCE_ID = 10L;
    private static final long TASK_ID = 100L;
    private static final long DEF_ID = 5L;
    private static final long ASSIGNEE = 7L;
    private static final long MANAGER = 8L;
    private static final long ORG = 1L;
    private static final long TARGET_ORG = 3L;

    private final ProcessTaskMapper taskMapper = mock(ProcessTaskMapper.class);
    private final ProcessInstanceMapper instanceMapper = mock(ProcessInstanceMapper.class);
    private final ProcessNodeMapper nodeMapper = mock(ProcessNodeMapper.class);
    private final ProcessDefinitionMapper definitionMapper = mock(ProcessDefinitionMapper.class);
    private final ObjectProvider<ProcessEngine> engineProvider = mock(ObjectProvider.class);
    private final ObjectProvider<DirectoryApi> directoryProvider = mock(ObjectProvider.class);
    private final ObjectProvider<OrgApi> orgProvider = mock(ObjectProvider.class);
    private final ObjectProvider<UserApi> userProvider = mock(ObjectProvider.class);
    private final ObjectProvider<SoDCheckApi> sodProvider = mock(ObjectProvider.class);
    private final ObjectProvider<NoticeApi> noticeProvider = mock(ObjectProvider.class);
    private final CrossOrgGrantManager crossOrgGrantManager = mock(CrossOrgGrantManager.class);
    private final WorkflowActionRecorder actionRecorder = mock(WorkflowActionRecorder.class);
    private final ProcessEngine engine = mock(ProcessEngine.class);
    private final TaskService taskService = mock(TaskService.class);
    private final DirectoryApi directoryApi = mock(DirectoryApi.class);
    private final OrgApi orgApi = mock(OrgApi.class);
    private final UserApi userApi = mock(UserApi.class);
    private final SoDCheckApi sodApi = mock(SoDCheckApi.class);
    private final NoticeApi noticeApi = mock(NoticeApi.class);

    private final TimeoutTaskProcessor processor = new TimeoutTaskProcessor(taskMapper, instanceMapper, nodeMapper,
            definitionMapper, engineProvider, directoryProvider, orgProvider, userProvider, sodProvider,
            noticeProvider, crossOrgGrantManager, actionRecorder);

    private ProcessTask task;
    private ProcessInstance instance;
    private ProcessDefinition definition;
    private ProcessNode node;

    @BeforeEach
    void setUp() {
        task = new ProcessTask();
        task.setId(TASK_ID);
        task.setInstanceId(INSTANCE_ID);
        task.setFlowableTaskId("ft-1");
        task.setNodeKey("approve");
        task.setNodeName("经理审批");
        task.setAssigneeId(ASSIGNEE);
        task.setAssigneeOrgId(ORG);
        task.setStatus("PENDING");
        task.setDueAt(NOW.minusSeconds(60));
        task.setRemindCount(0);
        task.setEscalationLevel(0);
        task.setVersion(0);

        instance = new ProcessInstance();
        instance.setId(INSTANCE_ID);
        instance.setDefinitionId(DEF_ID);
        instance.setDefKey("expense");
        instance.setTitle("差旅报销");
        instance.setOrgId(ORG);
        instance.setStatus("RUNNING");

        definition = new ProcessDefinition();
        definition.setId(DEF_ID);
        definition.setDefKey("expense");
        definition.setBizResourceCode("finance:payment");

        node = new ProcessNode();
        node.setDefinitionId(DEF_ID);
        node.setNodeKey("approve");
        node.setNodeName("经理审批");
        node.setTimeoutSeconds(3600);
        node.setTimeoutAction("REMIND");
        node.setRemindIntervalSeconds(600);

        when(taskMapper.selectById(TASK_ID)).thenReturn(task);
        when(taskMapper.lockById(TASK_ID)).thenReturn(TASK_ID);
        when(taskMapper.updateById(any(ProcessTask.class))).thenReturn(1);
        when(taskMapper.selectList(any())).thenReturn(List.of());
        when(instanceMapper.lockById(INSTANCE_ID)).thenReturn(INSTANCE_ID);
        when(instanceMapper.selectById(INSTANCE_ID)).thenReturn(instance);
        when(nodeMapper.selectOne(any())).thenReturn(node);
        when(definitionMapper.selectById(DEF_ID)).thenReturn(definition);
        when(engineProvider.getIfAvailable()).thenReturn(engine);
        when(engine.getTaskService()).thenReturn(taskService);
        when(directoryProvider.getIfAvailable()).thenReturn(directoryApi);
        when(orgProvider.getIfAvailable()).thenReturn(orgApi);
        when(userProvider.getIfAvailable()).thenReturn(userApi);
        when(sodProvider.getIfAvailable()).thenReturn(sodApi);
        when(noticeProvider.getIfAvailable()).thenReturn(noticeApi);
        when(noticeApi.publish(any(NoticePublishCmd.class))).thenReturn(999L);
        when(directoryApi.getUserPrimaryOrgId(ASSIGNEE)).thenReturn(ORG);
        when(directoryApi.getUserPrimaryOrgId(MANAGER)).thenReturn(TARGET_ORG);
        when(userApi.get(ASSIGNEE)).thenReturn(Optional.of(user(ASSIGNEE, "ACTIVE")));
        when(userApi.get(MANAGER)).thenReturn(Optional.of(user(MANAGER, "ACTIVE")));
        when(orgApi.get(ORG)).thenReturn(Optional.of(org(ORG, null, MANAGER)));
        when(sodApi.check(anyLong(), anyList())).thenReturn(new SoDCheckResultDTO(true, List.of()));
        when(crossOrgGrantManager.grantIfNeeded(any(), any(), anyLong())).thenReturn(null);
    }

    @Test
    @DisplayName("REMIND：发布超时提醒通知、累加提醒次数并记录系统动作")
    void remindPublishesNoticeUpdatesTaskAndRecordsAction() {
        processor.process(TASK_ID, NOW);

        assertThat(task.getRemindCount()).isEqualTo(1);
        assertThat(task.getLastRemindedAt()).isEqualTo(NOW);
        assertThat(task.getDueAt()).isEqualTo(NOW.minusSeconds(60));
        assertThat(task.getAssigneeId()).isEqualTo(ASSIGNEE);
        assertThat(task.getUpdatedBy()).isEqualTo(0L);
        verify(taskMapper).updateById(task);

        ArgumentCaptor<NoticePublishCmd> notice = ArgumentCaptor.forClass(NoticePublishCmd.class);
        verify(noticeApi).publish(notice.capture());
        assertThat(notice.getValue().title()).isEqualTo("审批超时提醒");
        assertThat(notice.getValue().scopeType()).isEqualTo("USER");
        assertThat(notice.getValue().targetType()).isEqualTo("USER");
        assertThat(notice.getValue().targetIds()).containsExactly(ASSIGNEE);
        assertThat(notice.getValue().publishTime()).isEqualTo(NOW);
        assertThat(notice.getValue().expireTime()).isEqualTo(NOW.plus(Duration.ofDays(7)));
        assertThat(notice.getValue().content()).contains("差旅报销").contains("经理审批");

        ArgumentCaptor<Map<String, Object>> detail = detailCaptor();
        verify(actionRecorder).record(eq(instance), eq(TASK_ID), eq("REMIND"), eq("approve"), eq(0L), isNull(),
                isNull(), detail.capture(), eq(NOW));
        assertThat(detail.getValue()).containsEntry("assignee", ASSIGNEE)
                .containsEntry("remindCount", 1);
    }

    @Test
    @DisplayName("REMIND：提醒间隔未到不重复提醒，到点再次提醒")
    void remindRespectsInterval() {
        task.setRemindCount(1);
        task.setLastRemindedAt(NOW.minusSeconds(599));

        processor.process(TASK_ID, NOW);

        verify(taskMapper, never()).updateById(any(ProcessTask.class));
        verify(noticeApi, never()).publish(any());
        verify(actionRecorder, never()).record(any(), any(), any(), any(), any(), any(), any(), any(), any());

        task.setLastRemindedAt(NOW.minusSeconds(600));

        processor.process(TASK_ID, NOW);

        assertThat(task.getRemindCount()).isEqualTo(2);
        verify(noticeApi).publish(any(NoticePublishCmd.class));
        ArgumentCaptor<Map<String, Object>> detail = detailCaptor();
        verify(actionRecorder).record(eq(instance), eq(TASK_ID), eq("REMIND"), eq("approve"), eq(0L), isNull(),
                isNull(), detail.capture(), eq(NOW));
        assertThat(detail.getValue()).containsEntry("remindCount", 2);
    }

    @Test
    @DisplayName("REMIND：未配置提醒间隔时只提醒一次")
    void remindWithoutIntervalRunsOnlyOnce() {
        node.setRemindIntervalSeconds(null);
        task.setRemindCount(1);
        task.setLastRemindedAt(NOW.minusSeconds(3600));

        processor.process(TASK_ID, NOW);

        verify(taskMapper, never()).updateById(any(ProcessTask.class));
        verify(noticeApi, never()).publish(any());
    }

    @Test
    @DisplayName("未到期、已挂起、已处理任务均不动作")
    void skipsNotDueSuspendedOrCompleted() {
        task.setDueAt(NOW.plusSeconds(1));
        processor.process(TASK_ID, NOW);
        verify(taskMapper, never()).updateById(any(ProcessTask.class));

        task.setDueAt(NOW.minusSeconds(1));
        instance.setStatus("SUSPENDED");
        processor.process(TASK_ID, NOW);
        verify(taskMapper, never()).updateById(any(ProcessTask.class));

        instance.setStatus("RUNNING");
        task.setStatus("COMPLETED");
        processor.process(TASK_ID, NOW);
        verify(taskMapper, never()).updateById(any(ProcessTask.class));
        verify(noticeApi, never()).publish(any());
    }

    @Test
    @DisplayName("ESCALATE：升级给当前办理人主组织负责人并通知新办理人")
    void escalateTransfersToOrgManagerAndNotifies() {
        node.setTimeoutAction("ESCALATE");

        processor.process(TASK_ID, NOW);

        verify(taskService).setAssignee("ft-1", String.valueOf(MANAGER));
        assertThat(task.getAssigneeId()).isEqualTo(MANAGER);
        assertThat(task.getAssigneeOrgId()).isEqualTo(TARGET_ORG);
        assertThat(task.getEscalationLevel()).isEqualTo(1);
        assertThat(task.getStatus()).isEqualTo("PENDING");
        verify(crossOrgGrantManager).grantIfNeeded(instance, definition, MANAGER);
        verify(taskMapper).updateById(task);

        ArgumentCaptor<Map<String, Object>> detail = detailCaptor();
        verify(actionRecorder).record(eq(instance), eq(TASK_ID), eq("ESCALATE"), eq("approve"), eq(0L), isNull(),
                isNull(), detail.capture(), eq(NOW));
        assertThat(detail.getValue()).containsEntry("from", ASSIGNEE).containsEntry("to", MANAGER);

        ArgumentCaptor<NoticePublishCmd> notice = ArgumentCaptor.forClass(NoticePublishCmd.class);
        verify(noticeApi).publish(notice.capture());
        assertThat(notice.getValue().targetIds()).containsExactly(MANAGER);
        assertThat(notice.getValue().title()).isEqualTo("审批超时升级通知");
    }

    @Test
    @DisplayName("ESCALATE：部门负责人是本人或已停用时沿组织向上找")
    void escalateWalksUpOrgChainSkippingSelfAndInactiveManagers() {
        node.setTimeoutAction("ESCALATE");
        long middleOrg = 2L;
        long rootOrg = 4L;
        long inactive = 9L;
        when(orgApi.get(ORG)).thenReturn(Optional.of(org(ORG, middleOrg, ASSIGNEE)));
        when(orgApi.get(middleOrg)).thenReturn(Optional.of(org(middleOrg, rootOrg, inactive)));
        when(orgApi.get(rootOrg)).thenReturn(Optional.of(org(rootOrg, null, MANAGER)));
        when(userApi.get(inactive)).thenReturn(Optional.of(user(inactive, "DISABLED")));

        processor.process(TASK_ID, NOW);

        verify(taskService).setAssignee("ft-1", String.valueOf(MANAGER));
        assertThat(task.getAssigneeId()).isEqualTo(MANAGER);
        assertThat(task.getEscalationLevel()).isEqualTo(1);
    }

    @Test
    @DisplayName("ESCALATE：组织链上无可升级负责人时记录跳过并只升级一次")
    void escalateRecordsSkippedWhenNoManager() {
        node.setTimeoutAction("ESCALATE");
        when(orgApi.get(ORG)).thenReturn(Optional.of(org(ORG, null, null)));

        processor.process(TASK_ID, NOW);

        assertThat(task.getAssigneeId()).isEqualTo(ASSIGNEE);
        assertThat(task.getEscalationLevel()).isEqualTo(1);
        assertThat(task.getStatus()).isEqualTo("PENDING");
        verify(taskService, never()).setAssignee(any(), any());
        verify(noticeApi, never()).publish(any());
        ArgumentCaptor<Map<String, Object>> detail = detailCaptor();
        verify(actionRecorder).record(eq(instance), eq(TASK_ID), eq("ESCALATE"), eq("approve"), eq(0L), isNull(),
                isNull(), detail.capture(), eq(NOW));
        assertThat(detail.getValue()).containsEntry("skipped", true);
        assertThat(String.valueOf(detail.getValue().get("reason"))).contains("负责人");

        processor.process(TASK_ID, NOW);

        verify(actionRecorder).record(eq(instance), eq(TASK_ID), eq("ESCALATE"), eq("approve"), eq(0L), isNull(),
                isNull(), anyMap(), eq(NOW));
    }

    @Test
    @DisplayName("ESCALATE：目标命中 SoD 冲突时跳过并记录原因")
    void escalateSkipsOnSodConflict() {
        node.setTimeoutAction("ESCALATE");
        node.setSodPermissionCode("finance:pay");
        when(sodApi.check(MANAGER, List.of("finance:pay")))
                .thenReturn(new SoDCheckResultDTO(false, List.of()));

        processor.process(TASK_ID, NOW);

        assertThat(task.getAssigneeId()).isEqualTo(ASSIGNEE);
        assertThat(task.getEscalationLevel()).isEqualTo(1);
        verify(taskService, never()).setAssignee(any(), any());
        verify(crossOrgGrantManager, never()).grantIfNeeded(any(), any(), anyLong());
        ArgumentCaptor<Map<String, Object>> detail = detailCaptor();
        verify(actionRecorder).record(eq(instance), eq(TASK_ID), eq("ESCALATE"), eq("approve"), eq(0L), isNull(),
                isNull(), detail.capture(), eq(NOW));
        assertThat(detail.getValue()).containsEntry("skipped", true);
        assertThat(String.valueOf(detail.getValue().get("reason"))).contains("SoD");
    }

    @Test
    @DisplayName("ESCALATE：目标已在同节点待办时跳过")
    void escalateSkipsWhenTargetAlreadyPending() {
        node.setTimeoutAction("ESCALATE");
        ProcessTask existing = new ProcessTask();
        existing.setId(101L);
        existing.setAssigneeId(MANAGER);
        existing.setStatus("PENDING");
        when(taskMapper.selectList(any())).thenReturn(List.of(existing));

        processor.process(TASK_ID, NOW);

        assertThat(task.getAssigneeId()).isEqualTo(ASSIGNEE);
        assertThat(task.getEscalationLevel()).isEqualTo(1);
        verify(taskService, never()).setAssignee(any(), any());
        verify(noticeApi, never()).publish(any());
        ArgumentCaptor<Map<String, Object>> detail = detailCaptor();
        verify(actionRecorder).record(eq(instance), eq(TASK_ID), eq("ESCALATE"), eq("approve"), eq(0L), isNull(),
                isNull(), detail.capture(), eq(NOW));
        assertThat(detail.getValue()).containsEntry("skipped", true);
        assertThat(String.valueOf(detail.getValue().get("reason"))).contains("待办");
    }

    @Test
    @DisplayName("ESCALATE：跨组织授权失败时记录跳过且不破坏任务状态")
    void escalateSkipsWhenGrantFails() {
        node.setTimeoutAction("ESCALATE");
        when(crossOrgGrantManager.grantIfNeeded(instance, definition, MANAGER))
                .thenThrow(new BusinessException(WorkflowErrorCode.WF_CROSS_ORG_GRANT_FAILED, "授权服务不可用"));

        processor.process(TASK_ID, NOW);

        assertThat(task.getAssigneeId()).isEqualTo(ASSIGNEE);
        assertThat(task.getAssigneeOrgId()).isEqualTo(ORG);
        assertThat(task.getStatus()).isEqualTo("PENDING");
        assertThat(task.getEscalationLevel()).isEqualTo(1);
        verify(taskService, never()).setAssignee(any(), any());
        verify(noticeApi, never()).publish(any());
        verify(taskMapper).updateById(task);
        ArgumentCaptor<Map<String, Object>> detail = detailCaptor();
        verify(actionRecorder).record(eq(instance), eq(TASK_ID), eq("ESCALATE"), eq("approve"), eq(0L), isNull(),
                isNull(), detail.capture(), eq(NOW));
        assertThat(detail.getValue()).containsEntry("skipped", true);
        assertThat(String.valueOf(detail.getValue().get("reason"))).contains("授权失败");
    }

    @Test
    @DisplayName("ESCALATE：escalation_level 已为 1 时不再重复升级")
    void escalateOnlyOnce() {
        node.setTimeoutAction("ESCALATE");
        task.setEscalationLevel(1);

        processor.process(TASK_ID, NOW);

        verify(taskMapper, never()).updateById(any(ProcessTask.class));
        verify(taskService, never()).setAssignee(any(), any());
        verify(noticeApi, never()).publish(any());
        verify(actionRecorder, never()).record(any(), any(), any(), any(), any(), any(), any(), any(), any());
    }

    @Test
    @DisplayName("通知服务发布异常时不回滚升级结果")
    void escalateKeepsResultWhenNoticeFails() {
        node.setTimeoutAction("ESCALATE");
        when(noticeApi.publish(any())).thenThrow(new IllegalStateException("notice down"));

        processor.process(TASK_ID, NOW);

        assertThat(task.getAssigneeId()).isEqualTo(MANAGER);
        assertThat(task.getEscalationLevel()).isEqualTo(1);
        verify(taskService).setAssignee("ft-1", String.valueOf(MANAGER));
        verify(actionRecorder).record(eq(instance), eq(TASK_ID), eq("ESCALATE"), eq("approve"), eq(0L), isNull(),
                isNull(), anyMap(), eq(NOW));
    }

    @SuppressWarnings("unchecked")
    private static ArgumentCaptor<Map<String, Object>> detailCaptor() {
        return ArgumentCaptor.forClass(Map.class);
    }

    private static UserDTO user(long id, String status) {
        return new UserDTO(id, "u" + id, null, null, null, null, null, status, false, false, null, null, null,
                List.of(), List.of());
    }

    private static OrgNodeDTO org(long id, Long parentId, Long managerUserId) {
        return new OrgNodeDTO(id, "org" + id, "组织" + id, null, "DEPT", parentId, "/" + id, 1, "ACTIVE",
                managerUserId, 0);
    }
}
