package com.eaio.workflow.application.instance;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyMap;
import static org.mockito.ArgumentMatchers.anyString;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.ArgumentMatchers.isNull;
import static org.mockito.Mockito.inOrder;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

import java.time.Instant;
import java.util.List;
import java.util.Map;
import java.util.Optional;

import com.eaio.common.exception.BusinessException;
import com.eaio.common.id.IdGenerator;
import com.eaio.iam.api.DirectoryApi;
import com.eaio.iam.api.SoDCheckApi;
import com.eaio.iam.api.TenantCtxProvider;
import com.eaio.iam.api.UserApi;
import com.eaio.iam.api.dto.TenantContext;
import com.eaio.iam.api.dto.SoDCheckResultDTO;
import com.eaio.iam.api.dto.UserDTO;
import com.eaio.platform.api.NoticeApi;
import com.eaio.platform.api.dto.NoticePublishCmd;
import com.eaio.workflow.api.dto.TaskAction;
import com.eaio.workflow.api.dto.TaskAddSignCmd;
import com.eaio.workflow.api.dto.TaskCompleteCmd;
import com.eaio.workflow.api.dto.TaskCompleteResult;
import com.eaio.workflow.api.dto.TaskTransferCmd;
import com.eaio.workflow.application.form.FormDataService;
import com.eaio.workflow.domain.definition.ProcessDefinition;
import com.eaio.workflow.domain.definition.ProcessNode;
import com.eaio.workflow.domain.instance.ProcessInstance;
import com.eaio.workflow.domain.instance.ProcessTask;
import com.eaio.workflow.infrastructure.persistence.mapper.ProcessDefinitionMapper;
import com.eaio.workflow.infrastructure.persistence.mapper.ProcessInstanceMapper;
import com.eaio.workflow.infrastructure.persistence.mapper.ProcessNodeMapper;
import com.eaio.workflow.infrastructure.persistence.mapper.ProcessTaskMapper;
import org.flowable.engine.ProcessEngine;
import org.flowable.engine.RuntimeService;
import org.flowable.engine.TaskService;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.mockito.ArgumentCaptor;
import org.mockito.InOrder;
import org.springframework.beans.factory.ObjectProvider;

class TaskAppServiceTest {

    private static final long USER = 99L;
    private static final long INSTANCE_ID = 10L;
    private static final long TASK_ID = 1L;
    private static final long DEF_ID = 5L;

    private final ProcessTaskMapper taskMapper = mock(ProcessTaskMapper.class);
    private final ProcessInstanceMapper instanceMapper = mock(ProcessInstanceMapper.class);
    private final ProcessNodeMapper nodeMapper = mock(ProcessNodeMapper.class);
    private final ProcessDefinitionMapper definitionMapper = mock(ProcessDefinitionMapper.class);
    private final IdGenerator idGenerator = mock(IdGenerator.class);
    private final TenantCtxProvider tenantCtxProvider = mock(TenantCtxProvider.class);
    private final ObjectProvider<ProcessEngine> engineProvider = mock(ObjectProvider.class);
    private final ObjectProvider<DirectoryApi> directoryProvider = mock(ObjectProvider.class);
    private final ObjectProvider<SoDCheckApi> sodProvider = mock(ObjectProvider.class);
    private final ObjectProvider<UserApi> userProvider = mock(ObjectProvider.class);
    private final WorkflowAccessChecker accessChecker = mock(WorkflowAccessChecker.class);
    private final NodeTaskRunner nodeTaskRunner = mock(NodeTaskRunner.class);
    private final CrossOrgGrantManager crossOrgGrantManager = mock(CrossOrgGrantManager.class);
    private final WorkflowActionRecorder actionRecorder = mock(WorkflowActionRecorder.class);
    private final FormDataService formDataService = mock(FormDataService.class);
    private final ObjectProvider<NoticeApi> noticeProvider = mock(ObjectProvider.class);
    private final ProcessEngine engine = mock(ProcessEngine.class);
    private final TaskService taskService = mock(TaskService.class);
    private final RuntimeService runtimeService = mock(RuntimeService.class);

    private final TaskAppService service = new TaskAppService(taskMapper, instanceMapper, nodeMapper,
            definitionMapper, idGenerator, tenantCtxProvider, engineProvider, directoryProvider, sodProvider,
            userProvider, accessChecker, nodeTaskRunner, crossOrgGrantManager, actionRecorder, formDataService,
            noticeProvider);

    private ProcessTask task;
    private ProcessInstance instance;
    private ProcessDefinition definition;

    @BeforeEach
    void setUp() {
        when(tenantCtxProvider.require()).thenReturn(new TenantContext(USER, "u", 1L, "/1", false, "s", 0));
        task = new ProcessTask();
        task.setId(TASK_ID);
        task.setInstanceId(INSTANCE_ID);
        task.setFlowableTaskId("ft-1");
        task.setNodeKey("approve");
        task.setNodeName("审批");
        task.setAssigneeId(USER);
        task.setStatus("PENDING");
        task.setVersion(0);
        instance = new ProcessInstance();
        instance.setId(INSTANCE_ID);
        instance.setDefinitionId(DEF_ID);
        instance.setDefKey("expense");
        instance.setDefVersion(1);
        instance.setFlowableInstanceId("pi-1");
        instance.setInitiatorId(USER);
        instance.setOrgId(1L);
        instance.setStatus("RUNNING");
        definition = new ProcessDefinition();
        definition.setId(DEF_ID);
        definition.setDefKey("expense");
        definition.setDefVersion(1);
        definition.setBpmnXml("<bpmn:definitions xmlns:bpmn=\"http://www.omg.org/spec/BPMN/20100524/MODEL\">"
                + "<bpmn:process id=\"expense\"><bpmn:startEvent id=\"start\"/>"
                + "<bpmn:userTask id=\"approve\"/><bpmn:endEvent id=\"end\"/>"
                + "<bpmn:sequenceFlow id=\"f1\" sourceRef=\"start\" targetRef=\"approve\"/>"
                + "<bpmn:sequenceFlow id=\"f2\" sourceRef=\"approve\" targetRef=\"end\"/>"
                + "</bpmn:process></bpmn:definitions>");
        when(taskMapper.selectById(TASK_ID)).thenReturn(task);
        when(instanceMapper.lockById(INSTANCE_ID)).thenReturn(INSTANCE_ID);
        when(instanceMapper.selectById(INSTANCE_ID)).thenReturn(instance);
        when(definitionMapper.selectById(DEF_ID)).thenReturn(definition);
        when(engineProvider.getIfAvailable()).thenReturn(engine);
        when(engine.getTaskService()).thenReturn(taskService);
        when(engine.getRuntimeService()).thenReturn(runtimeService);
        when(taskMapper.updateById(any(ProcessTask.class))).thenReturn(1);
        when(instanceMapper.updateById(any(ProcessInstance.class))).thenReturn(1);
        when(taskMapper.selectList(any())).thenReturn(List.of());
    }

    @Test
    @DisplayName("同意最后一人任务：实例完成并记录 COMPLETE 与完成事件")
    void approveLastTaskCompletesInstance() {
        when(nodeTaskRunner.createActiveTasks(instance, definition, USER))
                .thenReturn(new NodeTaskRunner.TaskCreationResult(List.of(), List.of()));

        TaskCompleteResult result = service.complete(new TaskCompleteCmd(TASK_ID, TaskAction.APPROVE,
                "同意", null, null, Map.of("outcome", "ok"), 0));

        assertThat(result.instanceEnded()).isTrue();
        assertThat(result.instanceStatus()).isEqualTo("COMPLETED");
        assertThat(result.result()).isEqualTo("APPROVED");
        assertThat(instance.getStatus()).isEqualTo("COMPLETED");
        assertThat(instance.getResult()).isEqualTo("APPROVED");
        assertThat(instance.getEndedAt()).isNotNull();
        verify(taskService).complete("ft-1", Map.of("outcome", "ok"));
        verify(crossOrgGrantManager).revokeIfNeeded(instance, definition);
        verify(actionRecorder).emitCompleted(eq(instance), eq(USER), isNull(), any());
    }

    @Test
    @DisplayName("驳回单人任务：实例终止并记录原因")
    void rejectTerminatesInstance() {
        TaskCompleteResult result = service.complete(new TaskCompleteCmd(TASK_ID, TaskAction.REJECT,
                "金额超标", null, null, null, 0));

        assertThat(result.instanceEnded()).isTrue();
        assertThat(result.instanceStatus()).isEqualTo("TERMINATED");
        assertThat(result.result()).isEqualTo("REJECTED");
        assertThat(instance.getStatus()).isEqualTo("TERMINATED");
        verify(runtimeService).deleteProcessInstance("pi-1", "金额超标");
        verify(actionRecorder).emitCompleted(eq(instance), eq(USER), eq("金额超标"), any());
    }

    @Test
    @DisplayName("非办理人处理任务被拒绝")
    void wrongAssigneeIsRejected() {
        task.setAssigneeId(1234L);

        assertThatThrownBy(() -> service.complete(new TaskCompleteCmd(TASK_ID, TaskAction.APPROVE,
                null, null, null, null, 0)))
                .isInstanceOf(BusinessException.class)
                .hasMessageContaining("非当前办理人");
        verify(taskMapper, never()).updateById(any(ProcessTask.class));
        verify(taskService, never()).complete(anyString(), anyMap());
    }

    @Test
    @DisplayName("版本不一致返回任务状态冲突且不调用引擎")
    void staleVersionConflicts() {
        assertThatThrownBy(() -> service.complete(new TaskCompleteCmd(TASK_ID, TaskAction.APPROVE,
                null, null, null, null, 7)))
                .isInstanceOf(BusinessException.class)
                .hasMessageContaining("任务版本冲突");
        verify(taskService, never()).complete(anyString(), anyMap());
        verify(taskMapper, never()).updateById(any(ProcessTask.class));
    }

    @Test
    @DisplayName("实例挂起时拒绝处理任务且不调用引擎")
    void suspendedInstanceRejectsTaskCompletion() {
        instance.setStatus("SUSPENDED");

        assertThatThrownBy(() -> service.complete(new TaskCompleteCmd(TASK_ID, TaskAction.APPROVE,
                null, null, null, null, 0)))
                .isInstanceOf(BusinessException.class)
                .hasMessageContaining("实例状态不允许处理任务");
        verify(taskService, never()).complete(anyString(), anyMap());
        verify(taskMapper, never()).updateById(any(ProcessTask.class));
    }

    @Test
    @DisplayName("转办目标命中 SoD 冲突时阻止分配并返回 23013")
    void transferTargetSodConflictIsRejected() {
        UserApi userApi = mock(UserApi.class);
        SoDCheckApi sodApi = mock(SoDCheckApi.class);
        when(userProvider.getIfAvailable()).thenReturn(userApi);
        when(sodProvider.getIfAvailable()).thenReturn(sodApi);
        when(userApi.get(88L)).thenReturn(Optional.of(new UserDTO(88L, "target", "目标", "目标", null, null,
                null, "ACTIVE", false, false, null, null, null, List.of(), List.of())));
        ProcessNode node = new ProcessNode();
        node.setNodeKey("approve");
        node.setSodPermissionCode("finance:payment:approve");
        when(nodeMapper.selectOne(any())).thenReturn(node);
        when(sodApi.check(88L, List.of("finance:payment:approve")))
                .thenReturn(new SoDCheckResultDTO(false, List.of()));

        assertThatThrownBy(() -> service.transfer(new TaskTransferCmd(TASK_ID, 88L, "转办", 0)))
                .isInstanceOf(BusinessException.class)
                .satisfies(ex -> assertThat(((BusinessException) ex).getCode()).isEqualTo(23013))
                .hasMessageContaining("SoD");
        verify(taskMapper, never()).updateById(any(ProcessTask.class));
    }

    @Test
    @DisplayName("同意任务时续期跨组织授权并写入审批审计详情")
    void approveRenewsGrantAndRecordsAuditDetail() {
        when(nodeTaskRunner.createActiveTasks(instance, definition, USER))
                .thenReturn(new NodeTaskRunner.TaskCreationResult(List.of(), List.of()));
        CrossOrgGrantManager.GrantInfo grant = new CrossOrgGrantManager.GrantInfo(77L, USER,
                "APPROVAL_CROSS_ORG", "finance:payment", "biz-1", List.of(1L),
                java.time.Instant.now(), java.time.Instant.now().plusSeconds(86400));
        when(crossOrgGrantManager.grantIfNeeded(instance, definition, USER)).thenReturn(grant);

        service.complete(new TaskCompleteCmd(TASK_ID, TaskAction.APPROVE, null, null, null, null, 0));

        verify(crossOrgGrantManager).grantIfNeeded(instance, definition, USER);
        @SuppressWarnings("unchecked")
        ArgumentCaptor<Map<String, Object>> detailCaptor = ArgumentCaptor.forClass(Map.class);
        verify(actionRecorder).record(eq(instance), eq(TASK_ID), eq("APPROVE"), eq("approve"), eq(USER),
                eq(1L), isNull(), detailCaptor.capture(), any());
        assertThat(detailCaptor.getValue()).containsEntry("grant", grant);
    }

    @Test
    @DisplayName("转办跨组织目标时创建临时授权并记录审计详情")
    void transferGrantsCrossOrgTarget() {
        CrossOrgGrantManager.GrantInfo grant = new CrossOrgGrantManager.GrantInfo(78L, 88L,
                "APPROVAL_CROSS_ORG", "finance:payment", "biz-1", List.of(2L),
                java.time.Instant.now(), java.time.Instant.now().plusSeconds(86400));
        when(crossOrgGrantManager.grantIfNeeded(instance, definition, 88L)).thenReturn(grant);

        service.transfer(new TaskTransferCmd(TASK_ID, 88L, "转办", 0));

        verify(crossOrgGrantManager).grantIfNeeded(instance, definition, 88L);
        verify(taskService).setAssignee("ft-1", "88");
        @SuppressWarnings("unchecked")
        ArgumentCaptor<Map<String, Object>> detailCaptor = ArgumentCaptor.forClass(Map.class);
        verify(actionRecorder).record(eq(instance), eq(TASK_ID), eq("TRANSFER"), eq("approve"), eq(USER),
                eq(1L), eq("转办"), detailCaptor.capture(), any());
        assertThat(detailCaptor.getValue()).containsEntry("to", 88L).containsEntry("grant", grant);
    }

    @Test
    @DisplayName("转办目标授权失败时阻止转办")
    void transferBlockedWhenGrantFails() {
        when(crossOrgGrantManager.grantIfNeeded(instance, definition, 88L))
                .thenThrow(new BusinessException(com.eaio.workflow.api.WorkflowErrorCode
                        .WF_CROSS_ORG_GRANT_FAILED, "授权服务不可用"));

        assertThatThrownBy(() -> service.transfer(new TaskTransferCmd(TASK_ID, 88L, "转办", 0)))
                .isInstanceOf(BusinessException.class)
                .satisfies(ex -> assertThat(((BusinessException) ex).getCode()).isEqualTo(23023));
        verify(taskMapper, never()).updateById(any(ProcessTask.class));
    }

    @Test
    @DisplayName("加签目标授权失败时阻止新增待办")
    void addSignBlockedWhenGrantFails() {
        ProcessNode node = new ProcessNode();
        node.setNodeKey("approve");
        node.setMultiInstanceMode("ALL");
        when(nodeMapper.selectOne(any())).thenReturn(node);
        when(crossOrgGrantManager.grantIfNeeded(instance, definition, 88L))
                .thenThrow(new BusinessException(com.eaio.workflow.api.WorkflowErrorCode
                        .WF_CROSS_ORG_GRANT_FAILED, "授权服务不可用"));

        assertThatThrownBy(() -> service.addSign(new TaskAddSignCmd(TASK_ID, 88L, "加签", 0)))
                .isInstanceOf(BusinessException.class)
                .satisfies(ex -> assertThat(((BusinessException) ex).getCode()).isEqualTo(23023));
        verify(taskMapper, never()).insert(any(ProcessTask.class));
    }

    @Test
    @DisplayName("会签中间同意只更新本地任务与变量，不调用引擎完成节点")
    void allModeWaitsForRemainingPendingTasks() {
        ProcessNode node = new ProcessNode();
        node.setNodeKey("approve");
        node.setMultiInstanceMode("ALL");
        when(nodeMapper.selectOne(any())).thenReturn(node);
        ProcessTask sibling = new ProcessTask();
        sibling.setId(2L);
        sibling.setStatus("PENDING");
        when(taskMapper.selectList(any())).thenReturn(List.of(sibling));

        TaskCompleteResult result = service.complete(new TaskCompleteCmd(TASK_ID, TaskAction.APPROVE,
                "同意", null, null, Map.of("approved", true), 0));

        assertThat(result.instanceEnded()).isFalse();
        assertThat(instance.getStatus()).isEqualTo("RUNNING");
        assertThat(task.getStatus()).isEqualTo("COMPLETED");
        verify(runtimeService).setVariables("pi-1", Map.of("approved", true));
        verify(taskService, never()).complete(anyString(), anyMap());
        verify(actionRecorder).record(eq(instance), eq(TASK_ID), eq("APPROVE"), eq("approve"), eq(USER),
                eq(1L), eq("同意"), any(), any());
    }

    @Test
    @DisplayName("会签最后一人同意后完成引擎节点并结束实例")
    void allModeCompletesWhenNoPendingTasksRemain() {
        ProcessNode node = new ProcessNode();
        node.setNodeKey("approve");
        node.setMultiInstanceMode("ALL");
        when(nodeMapper.selectOne(any())).thenReturn(node);
        when(nodeTaskRunner.createActiveTasks(instance, definition, USER))
                .thenReturn(new NodeTaskRunner.TaskCreationResult(List.of(), List.of()));

        TaskCompleteResult result = service.complete(new TaskCompleteCmd(TASK_ID, TaskAction.APPROVE,
                "同意", null, null, null, 0));

        assertThat(result.instanceEnded()).isTrue();
        assertThat(instance.getStatus()).isEqualTo("COMPLETED");
        verify(taskService).complete(eq("ft-1"), anyMap());
    }

    @Test
    @DisplayName("或签同意取消同节点其余待办并完成引擎节点")
    void anyModeCancelsSiblingsOnFirstApproval() {
        ProcessNode node = new ProcessNode();
        node.setNodeKey("approve");
        node.setMultiInstanceMode("ANY");
        when(nodeMapper.selectOne(any())).thenReturn(node);
        ProcessTask sibling = new ProcessTask();
        sibling.setId(2L);
        sibling.setStatus("PENDING");
        when(taskMapper.selectList(any())).thenReturn(List.of(sibling));
        when(nodeTaskRunner.createActiveTasks(instance, definition, USER))
                .thenReturn(new NodeTaskRunner.TaskCreationResult(List.of(), List.of()));

        service.complete(new TaskCompleteCmd(TASK_ID, TaskAction.APPROVE, null, null, null, null, 0));

        assertThat(sibling.getStatus()).isEqualTo("CANCELLED");
        assertThat(sibling.getAction()).isEqualTo("CANCEL");
        verify(taskService).complete(eq("ft-1"), anyMap());
    }

    @Test
    @DisplayName("NONE 节点加签后按会签语义等待加签任务同意")
    void noneModeWithAddSignWaitsForAddedTask() {
        ProcessNode node = new ProcessNode();
        node.setNodeKey("approve");
        node.setNodeType("USER_TASK");
        node.setMultiInstanceMode("NONE");
        when(nodeMapper.selectOne(any())).thenReturn(node);
        when(actionRecorder.existsAction(eq(INSTANCE_ID), eq("approve"), eq("ADD_SIGN"), any()))
                .thenReturn(true);
        ProcessTask added = new ProcessTask();
        added.setId(2L);
        added.setStatus("PENDING");
        when(taskMapper.selectList(any())).thenReturn(List.of(added));

        TaskCompleteResult result = service.complete(new TaskCompleteCmd(TASK_ID, TaskAction.APPROVE,
                null, null, null, null, 0));

        assertThat(result.instanceEnded()).isFalse();
        verify(taskService, never()).complete(anyString(), anyMap());
    }

    @Test
    @DisplayName("转办目标已在当前节点待办时返回 23022")
    void transferRejectsTargetAlreadyPending() {
        ProcessTask existing = new ProcessTask();
        existing.setId(2L);
        existing.setAssigneeId(88L);
        when(taskMapper.selectList(any())).thenReturn(List.of(existing));

        assertThatThrownBy(() -> service.transfer(new TaskTransferCmd(TASK_ID, 88L, "转办", 0)))
                .isInstanceOf(BusinessException.class)
                .satisfies(ex -> assertThat(((BusinessException) ex).getCode()).isEqualTo(23022));
        verify(taskService, never()).setAssignee(anyString(), anyString());
        verify(taskMapper, never()).updateById(any(ProcessTask.class));
    }

    @Test
    @DisplayName("NONE 节点允许加签并校验目标已在当前节点待办")
    void addSignAllowedOnNoneNodeAndRejectsDuplicateTarget() {
        ProcessNode node = new ProcessNode();
        node.setNodeKey("approve");
        node.setNodeType("USER_TASK");
        node.setMultiInstanceMode("NONE");
        when(nodeMapper.selectOne(any())).thenReturn(node);

        service.addSign(new TaskAddSignCmd(TASK_ID, 88L, "加签", 0));

        verify(taskMapper).insert(any(ProcessTask.class));
        verify(actionRecorder).record(eq(instance), eq(TASK_ID), eq("ADD_SIGN"), eq("approve"), eq(USER),
                eq(1L), eq("加签"), any(), any());

        ProcessTask existing = new ProcessTask();
        existing.setId(2L);
        existing.setAssigneeId(88L);
        when(taskMapper.selectList(any())).thenReturn(List.of(existing));

        assertThatThrownBy(() -> service.addSign(new TaskAddSignCmd(TASK_ID, 88L, "加签", 0)))
                .isInstanceOf(BusinessException.class)
                .satisfies(ex -> assertThat(((BusinessException) ex).getCode()).isEqualTo(23011));
    }

    @Test
    @DisplayName("催办 10 分钟内重复提交返回 23025 且不重复写动作")
    void urgeRejectsWithinTenMinutes() {
        when(actionRecorder.hasRecentAction(eq(TASK_ID), eq("URGE"), any())).thenReturn(true);

        assertThatThrownBy(() -> service.urge(TASK_ID))
                .isInstanceOf(BusinessException.class)
                .satisfies(ex -> assertThat(((BusinessException) ex).getCode()).isEqualTo(23025));
        verify(taskMapper, never()).updateById(any(ProcessTask.class));
        verify(actionRecorder, never()).record(any(), any(), anyString(), any(), any(), any(), any(), any(),
                any());
    }

    @Test
    @DisplayName("催办向待办人发布站内公告并写 URGE 动作")
    void urgePublishesNoticeAndRecordsAction() {
        NoticeApi noticeApi = mock(NoticeApi.class);
        when(noticeProvider.getIfAvailable()).thenReturn(noticeApi);
        when(noticeApi.publish(any(NoticePublishCmd.class))).thenReturn(55L);
        when(taskMapper.selectList(any())).thenReturn(List.of(task));

        service.urge(TASK_ID);

        assertThat(task.getRemindCount()).isEqualTo(1);
        assertThat(task.getLastRemindedAt()).isNotNull();
        ArgumentCaptor<NoticePublishCmd> noticeCaptor = ArgumentCaptor.forClass(NoticePublishCmd.class);
        verify(noticeApi).publish(noticeCaptor.capture());
        NoticePublishCmd published = noticeCaptor.getValue();
        assertThat(published.scopeType()).isEqualTo("USER");
        assertThat(published.targetType()).isEqualTo("USER");
        assertThat(published.targetIds()).containsExactly(USER);
        @SuppressWarnings("unchecked")
        ArgumentCaptor<Map<String, Object>> detailCaptor = ArgumentCaptor.forClass(Map.class);
        verify(actionRecorder).record(eq(instance), eq(TASK_ID), eq("URGE"), eq("approve"), eq(USER), eq(1L),
                isNull(), detailCaptor.capture(), any());
        assertThat(detailCaptor.getValue()).containsEntry("noticeId", 55L)
                .containsEntry("assignees", List.of(USER));
    }

    @Test
    @DisplayName("超过 10 分钟的本次催办允许再次发送")
    void urgeAllowedAfterTenMinutes() {
        task.setLastRemindedAt(Instant.now().minusSeconds(601));
        when(taskMapper.selectList(any())).thenReturn(List.of(task));

        service.urge(TASK_ID);

        verify(taskMapper).updateById(task);
        verify(actionRecorder).record(eq(instance), eq(TASK_ID), eq("URGE"), eq("approve"), eq(USER), eq(1L),
                isNull(), any(), any());
    }

    @Test
    @DisplayName("并发送审导致乐观锁更新失败时返回 23011 且不触发引擎完成")
    void approveConcurrentUpdateConflictStopsBeforeEngine() {
        when(taskMapper.updateById(any(ProcessTask.class))).thenReturn(0);

        assertThatThrownBy(() -> service.complete(new TaskCompleteCmd(TASK_ID, TaskAction.APPROVE,
                null, null, null, null, 0)))
                .isInstanceOf(BusinessException.class)
                .satisfies(ex -> assertThat(((BusinessException) ex).getCode()).isEqualTo(23011));
        InOrder lockOrder = inOrder(instanceMapper, taskMapper);
        lockOrder.verify(instanceMapper).lockById(INSTANCE_ID);
        lockOrder.verify(taskMapper).lockById(TASK_ID);
        verify(taskMapper).lockById(TASK_ID);
        verify(taskService, never()).complete(anyString(), anyMap());
        verify(actionRecorder, never()).record(any(), any(), anyString(), any(), any(), any(), any(), any(),
                any());
    }

    @Test
    @DisplayName("并发转办导致乐观锁更新失败时返回 23011 且不写动作记录")
    void transferConcurrentUpdateConflictDoesNotRecordAction() {
        when(taskMapper.updateById(any(ProcessTask.class))).thenReturn(0);

        assertThatThrownBy(() -> service.transfer(new TaskTransferCmd(TASK_ID, 88L, null, 0)))
                .isInstanceOf(BusinessException.class)
                .satisfies(ex -> assertThat(((BusinessException) ex).getCode()).isEqualTo(23011));
        InOrder lockOrder = inOrder(instanceMapper, taskMapper);
        lockOrder.verify(instanceMapper).lockById(INSTANCE_ID);
        lockOrder.verify(taskMapper).lockById(TASK_ID);
        verify(taskMapper).lockById(TASK_ID);
        verify(actionRecorder, never()).record(any(), any(), anyString(), any(), any(), any(), any(), any(),
                any());
    }
}
