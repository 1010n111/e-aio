package com.eaio.workflow.application.instance;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyMap;
import static org.mockito.ArgumentMatchers.anyString;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.ArgumentMatchers.isNull;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

import java.util.List;

import com.baomidou.mybatisplus.core.MybatisConfiguration;
import com.baomidou.mybatisplus.core.metadata.TableInfoHelper;
import com.eaio.common.exception.BusinessException;
import com.eaio.common.id.IdGenerator;
import com.eaio.iam.api.TenantCtxProvider;
import com.eaio.iam.api.dto.TenantContext;
import com.eaio.workflow.api.dto.ProcessStartCmd;
import com.eaio.workflow.application.form.FormDataService;
import com.eaio.workflow.domain.definition.ProcessDefinition;
import com.eaio.workflow.domain.instance.ProcessInstance;
import com.eaio.workflow.domain.instance.ProcessTask;
import com.eaio.workflow.infrastructure.persistence.mapper.ProcessActionMapper;
import com.eaio.workflow.infrastructure.persistence.mapper.ProcessDefinitionMapper;
import com.eaio.workflow.infrastructure.persistence.mapper.ProcessInstanceMapper;
import com.eaio.workflow.infrastructure.persistence.mapper.ProcessTaskMapper;
import org.flowable.engine.ProcessEngine;
import org.flowable.engine.RepositoryService;
import org.flowable.engine.RuntimeService;
import org.flowable.engine.repository.ProcessDefinitionQuery;
import org.apache.ibatis.builder.MapperBuilderAssistant;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.mockito.ArgumentCaptor;
import org.springframework.beans.factory.ObjectProvider;
import org.springframework.dao.DuplicateKeyException;

class InstanceAppServiceTest {

    @BeforeAll
    static void initTableInfo() {
        MapperBuilderAssistant assistant = new MapperBuilderAssistant(new MybatisConfiguration(), "");
        TableInfoHelper.initTableInfo(assistant, ProcessInstance.class);
        TableInfoHelper.initTableInfo(assistant, ProcessTask.class);
        TableInfoHelper.initTableInfo(assistant, ProcessDefinition.class);
    }

    private static final long USER = 99L;
    private static final long INSTANCE_ID = 10L;
    private static final long DEF_ID = 5L;
    private static final long NEW_INSTANCE_ID = 100L;

    private final ProcessDefinitionMapper definitionMapper = mock(ProcessDefinitionMapper.class);
    private final ProcessInstanceMapper instanceMapper = mock(ProcessInstanceMapper.class);
    private final ProcessTaskMapper taskMapper = mock(ProcessTaskMapper.class);
    private final ProcessActionMapper actionMapper = mock(ProcessActionMapper.class);
    private final IdGenerator idGenerator = mock(IdGenerator.class);
    private final TenantCtxProvider tenantCtxProvider = mock(TenantCtxProvider.class);
    private final ObjectProvider<ProcessEngine> engineProvider = mock(ObjectProvider.class);
    private final WorkflowAccessChecker accessChecker = mock(WorkflowAccessChecker.class);
    private final NodeTaskRunner nodeTaskRunner = mock(NodeTaskRunner.class);
    private final CrossOrgGrantManager crossOrgGrantManager = mock(CrossOrgGrantManager.class);
    private final WorkflowActionRecorder actionRecorder = mock(WorkflowActionRecorder.class);
    private final FormDataService formDataService = mock(FormDataService.class);
    private final ProcessEngine engine = mock(ProcessEngine.class);
    private final RepositoryService repositoryService = mock(RepositoryService.class);
    private final RuntimeService runtimeService = mock(RuntimeService.class);

    private final InstanceAppService service = new InstanceAppService(definitionMapper, instanceMapper,
            taskMapper, actionMapper, idGenerator, tenantCtxProvider, engineProvider, accessChecker,
            nodeTaskRunner, crossOrgGrantManager, actionRecorder, formDataService);

    private ProcessInstance instance;
    private ProcessDefinition definition;

    @BeforeEach
    void setUp() {
        when(tenantCtxProvider.require())
                .thenReturn(new TenantContext(USER, "u", 1L, "/1", false, "s", 0));
        instance = new ProcessInstance();
        instance.setId(INSTANCE_ID);
        instance.setDefinitionId(DEF_ID);
        instance.setDefKey("expense");
        instance.setDefVersion(2);
        instance.setFlowableInstanceId("pi-1");
        instance.setInitiatorId(USER);
        instance.setOrgId(1L);
        instance.setStatus("RUNNING");
        instance.setCurrentNodeKey("approve");
        instance.setCurrentNodeName("审批");
        definition = new ProcessDefinition();
        definition.setId(DEF_ID);
        definition.setDefKey("expense");
        definition.setDefVersion(2);
        definition.setStatus("PUBLISHED");
        definition.setFlowableDefId("dep-1");
        definition.setBpmnXml("<bpmn:definitions xmlns:bpmn=\"http://www.omg.org/spec/BPMN/20100524/MODEL\">"
                + "<bpmn:process id=\"expense\"><bpmn:startEvent id=\"start\"/>"
                + "<bpmn:userTask id=\"approve\"/><bpmn:endEvent id=\"end\"/>"
                + "<bpmn:sequenceFlow id=\"f1\" sourceRef=\"start\" targetRef=\"approve\"/>"
                + "<bpmn:sequenceFlow id=\"f2\" sourceRef=\"approve\" targetRef=\"end\"/>"
                + "</bpmn:process></bpmn:definitions>");
        when(instanceMapper.lockById(INSTANCE_ID)).thenReturn(INSTANCE_ID);
        when(instanceMapper.selectById(INSTANCE_ID)).thenReturn(instance);
        when(definitionMapper.selectById(DEF_ID)).thenReturn(definition);
        when(engineProvider.getIfAvailable()).thenReturn(engine);
        when(engine.getRepositoryService()).thenReturn(repositoryService);
        when(engine.getRuntimeService()).thenReturn(runtimeService);
        when(idGenerator.nextId()).thenReturn(NEW_INSTANCE_ID);
        when(instanceMapper.updateById(any(ProcessInstance.class))).thenReturn(1);
        when(taskMapper.updateById(any(ProcessTask.class))).thenReturn(1);
    }

    private ProcessStartCmd startCmd() {
        return new ProcessStartCmd("expense", null, "expense", "E-1", "报销", null, null, null, null, null);
    }

    private void stubFlowableStart() {
        ProcessDefinitionQuery query = mock(ProcessDefinitionQuery.class);
        org.flowable.engine.repository.ProcessDefinition flowableDefinition =
                mock(org.flowable.engine.repository.ProcessDefinition.class);
        org.flowable.engine.runtime.ProcessInstance flowableInstance =
                mock(org.flowable.engine.runtime.ProcessInstance.class);
        when(repositoryService.createProcessDefinitionQuery()).thenReturn(query);
        when(query.deploymentId("dep-1")).thenReturn(query);
        when(query.processDefinitionKey("expense")).thenReturn(query);
        when(query.singleResult()).thenReturn(flowableDefinition);
        when(flowableDefinition.getId()).thenReturn("flow-def-1");
        when(runtimeService.startProcessInstanceById(eq("flow-def-1"), eq(String.valueOf(NEW_INSTANCE_ID)), anyMap()))
                .thenReturn(flowableInstance);
        when(flowableInstance.getId()).thenReturn("pi-100");
    }

    @Test
    @DisplayName("同一业务键已有活动实例时拒绝发起且不启动引擎")
    void startRejectsDuplicateActiveBusinessKey() {
        when(definitionMapper.selectOne(any())).thenReturn(definition);
        when(instanceMapper.selectCount(any())).thenReturn(1L);

        assertThatThrownBy(() -> service.start(startCmd()))
                .isInstanceOf(BusinessException.class)
                .hasMessageContaining("同一单据已有活动实例");
        verify(instanceMapper, never()).insert(any(ProcessInstance.class));
        verify(runtimeService, never()).startProcessInstanceById(anyString(), anyString(), anyMap());
    }

    @Test
    @DisplayName("START 绑定表单但未提供 formData 时返回 23016 且不启动引擎")
    void startRejectsMissingFormDataWhenStartFormBound() {
        when(definitionMapper.selectOne(any())).thenReturn(definition);
        when(instanceMapper.selectCount(any())).thenReturn(0L);
        when(formDataService.hasBinding(DEF_ID, "START")).thenReturn(true);

        assertThatThrownBy(() -> service.start(startCmd()))
                .isInstanceOf(BusinessException.class)
                .hasMessageContaining("formData")
                .extracting(ex -> ((BusinessException) ex).getCode()).isEqualTo(23016);
        verify(instanceMapper, never()).insert(any(ProcessInstance.class));
        verify(runtimeService, never()).startProcessInstanceById(anyString(), anyString(), anyMap());
        verify(formDataService, never()).prepare(any(), any(), any(), any());
    }

    @Test
    @DisplayName("并发发起命中唯一索引时映射为业务错误")
    void startMapsDuplicateKeyToBusinessError() {
        when(definitionMapper.selectOne(any())).thenReturn(definition);
        when(instanceMapper.selectCount(any())).thenReturn(0L);
        stubFlowableStart();
        when(instanceMapper.insert(any(ProcessInstance.class))).thenThrow(new DuplicateKeyException("dup"));

        assertThatThrownBy(() -> service.start(startCmd()))
                .isInstanceOf(BusinessException.class)
                .hasMessageContaining("同一单据已有活动实例");
    }

    @Test
    @DisplayName("发起成功固定定义版本并记录当前节点")
    void startFixesDefinitionVersionAndCreatesTask() {
        when(definitionMapper.selectOne(any())).thenReturn(definition);
        when(instanceMapper.selectCount(any())).thenReturn(0L);
        stubFlowableStart();
        ProcessTask task = new ProcessTask();
        task.setId(1L);
        task.setNodeKey("approve");
        task.setNodeName("审批");
        when(nodeTaskRunner.createActiveTasks(any(ProcessInstance.class), eq(definition), eq(USER)))
                .thenReturn(new NodeTaskRunner.TaskCreationResult(List.of(task), List.of()));

        long id = service.start(startCmd());

        assertThat(id).isEqualTo(NEW_INSTANCE_ID);
        ArgumentCaptor<ProcessInstance> captor = ArgumentCaptor.forClass(ProcessInstance.class);
        verify(instanceMapper).insert(captor.capture());
        ProcessInstance inserted = captor.getValue();
        assertThat(inserted.getDefinitionId()).isEqualTo(DEF_ID);
        assertThat(inserted.getDefVersion()).isEqualTo(2);
        assertThat(inserted.getStatus()).isEqualTo("RUNNING");
        assertThat(inserted.getCurrentNodeKey()).isEqualTo("approve");
        assertThat(inserted.getInitiatorId()).isEqualTo(USER);
        verify(runtimeService).startProcessInstanceById(eq("flow-def-1"), eq(String.valueOf(NEW_INSTANCE_ID)), anyMap());
        verify(actionRecorder).record(eq(inserted), isNull(), eq("START"), eq("approve"), eq(USER), eq(1L),
                isNull(), any(), any());
    }

    @Test
    @DisplayName("发起后无待办任务则实例直接完成")
    void startWithNoTasksCompletesInstance() {
        when(definitionMapper.selectOne(any())).thenReturn(definition);
        when(instanceMapper.selectCount(any())).thenReturn(0L);
        stubFlowableStart();
        when(nodeTaskRunner.createActiveTasks(any(ProcessInstance.class), eq(definition), eq(USER)))
                .thenReturn(new NodeTaskRunner.TaskCreationResult(List.of(), List.of()));

        service.start(startCmd());

        ArgumentCaptor<ProcessInstance> captor = ArgumentCaptor.forClass(ProcessInstance.class);
        verify(instanceMapper).insert(captor.capture());
        ProcessInstance inserted = captor.getValue();
        assertThat(inserted.getStatus()).isEqualTo("COMPLETED");
        assertThat(inserted.getResult()).isEqualTo("APPROVED");
        assertThat(inserted.getEndedAt()).isNotNull();
        verify(actionRecorder).record(eq(inserted), isNull(), eq("COMPLETE"), isNull(), eq(USER), eq(1L),
                isNull(), isNull(), any());
        verify(actionRecorder).emitCompleted(eq(inserted), eq(USER), isNull(), any());
    }

    @Test
    @DisplayName("挂起运行中实例：引擎挂起并写 SUSPEND 动作")
    void suspendRunningInstance() {
        service.suspend(INSTANCE_ID, "维护");

        assertThat(instance.getStatus()).isEqualTo("SUSPENDED");
        verify(runtimeService).suspendProcessInstanceById("pi-1");
        verify(actionRecorder).record(eq(instance), isNull(), eq("SUSPEND"), eq("approve"), eq(USER), eq(1L),
                eq("维护"), isNull(), any());
    }

    @Test
    @DisplayName("非发起人无挂起权限时返回 FORBIDDEN")
    void suspendRejectsNonInitiatorWithoutPermission() {
        instance.setInitiatorId(1234L);

        assertThatThrownBy(() -> service.suspend(INSTANCE_ID, "维护"))
                .isInstanceOf(BusinessException.class)
                .hasMessageContaining("无权挂起")
                .satisfies(ex -> assertThat(((BusinessException) ex).getCode()).isEqualTo(10403));
        verify(runtimeService, never()).suspendProcessInstanceById(anyString());
        verify(instanceMapper, never()).updateById(any(ProcessInstance.class));
    }

    @Test
    @DisplayName("非发起人具备挂起权限时可以挂起")
    void suspendAllowsNonInitiatorWithPermission() {
        instance.setInitiatorId(1234L);
        when(accessChecker.hasAuthority("workflow:instance:suspend")).thenReturn(true);

        service.suspend(INSTANCE_ID, "维护");

        assertThat(instance.getStatus()).isEqualTo("SUSPENDED");
        verify(runtimeService).suspendProcessInstanceById("pi-1");
    }

    @Test
    @DisplayName("超级管理员无需挂起权限即可挂起")
    void suspendAllowsSuperAdmin() {
        instance.setInitiatorId(1234L);
        when(tenantCtxProvider.require())
                .thenReturn(new TenantContext(USER, "u", 1L, "/1", true, "s", 0));

        service.suspend(INSTANCE_ID, "维护");

        assertThat(instance.getStatus()).isEqualTo("SUSPENDED");
        verify(runtimeService).suspendProcessInstanceById("pi-1");
    }

    @Test
    @DisplayName("非运行中实例不可挂起")
    void suspendRejectsNonRunningInstance() {
        instance.setStatus("COMPLETED");

        assertThatThrownBy(() -> service.suspend(INSTANCE_ID, "维护"))
                .isInstanceOf(BusinessException.class)
                .hasMessageContaining("仅运行中的实例可以挂起");
        verify(runtimeService, never()).suspendProcessInstanceById(anyString());
    }

    @Test
    @DisplayName("恢复挂起实例：引擎激活并回到 RUNNING")
    void resumeSuspendedInstance() {
        instance.setStatus("SUSPENDED");

        service.resume(INSTANCE_ID);

        assertThat(instance.getStatus()).isEqualTo("RUNNING");
        verify(runtimeService).activateProcessInstanceById("pi-1");
        verify(actionRecorder).record(eq(instance), isNull(), eq("RESUME"), eq("approve"), eq(USER), eq(1L),
                isNull(), isNull(), any());
    }

    @Test
    @DisplayName("非发起人无恢复权限时返回 FORBIDDEN")
    void resumeRejectsNonInitiatorWithoutPermission() {
        instance.setStatus("SUSPENDED");
        instance.setInitiatorId(1234L);

        assertThatThrownBy(() -> service.resume(INSTANCE_ID))
                .isInstanceOf(BusinessException.class)
                .hasMessageContaining("无权恢复")
                .satisfies(ex -> assertThat(((BusinessException) ex).getCode()).isEqualTo(10403));
        verify(runtimeService, never()).activateProcessInstanceById(anyString());
        verify(instanceMapper, never()).updateById(any(ProcessInstance.class));
    }

    @Test
    @DisplayName("非发起人具备恢复权限时可以恢复")
    void resumeAllowsNonInitiatorWithPermission() {
        instance.setStatus("SUSPENDED");
        instance.setInitiatorId(1234L);
        when(accessChecker.hasAuthority("workflow:instance:resume")).thenReturn(true);

        service.resume(INSTANCE_ID);

        assertThat(instance.getStatus()).isEqualTo("RUNNING");
        verify(runtimeService).activateProcessInstanceById("pi-1");
    }

    @Test
    @DisplayName("终止活动实例：取消待办、删除引擎实例、写 TERMINATE 与完成事件")
    void terminateCancelsTasksAndEndsInstance() {
        ProcessTask pending = new ProcessTask();
        pending.setId(11L);
        pending.setStatus("PENDING");
        when(taskMapper.selectList(any())).thenReturn(List.of(pending));

        service.terminate(INSTANCE_ID, "取消");

        assertThat(instance.getStatus()).isEqualTo("TERMINATED");
        assertThat(instance.getResult()).isNull();
        assertThat(instance.getEndedAt()).isNotNull();
        assertThat(pending.getStatus()).isEqualTo("CANCELLED");
        assertThat(pending.getAction()).isEqualTo("CANCEL");
        verify(runtimeService).deleteProcessInstance("pi-1", "取消");
        verify(crossOrgGrantManager).revokeIfNeeded(instance, definition);
        verify(actionRecorder).record(eq(instance), isNull(), eq("TERMINATE"), eq("approve"), eq(USER), eq(1L),
                eq("取消"), isNull(), any());
        verify(actionRecorder).emitCompleted(eq(instance), eq(USER), eq("取消"), any());
    }

    @Test
    @DisplayName("终止挂起实例前先激活引擎实例")
    void terminateSuspendedInstanceActivatesFirst() {
        instance.setStatus("SUSPENDED");
        when(taskMapper.selectList(any())).thenReturn(List.of());

        service.terminate(INSTANCE_ID, "取消");

        verify(runtimeService).activateProcessInstanceById("pi-1");
        verify(runtimeService).deleteProcessInstance("pi-1", "取消");
    }

    @Test
    @DisplayName("非发起人不可撤回")
    void withdrawRejectsNonInitiator() {
        instance.setInitiatorId(1234L);

        assertThatThrownBy(() -> service.withdraw(INSTANCE_ID, "撤回"))
                .isInstanceOf(BusinessException.class)
                .hasMessageContaining("仅发起人可以撤回");
        verify(runtimeService, never()).deleteProcessInstance(anyString(), anyString());
    }

    @Test
    @DisplayName("已有任务处理结果时不可撤回")
    void withdrawRejectsWhenTaskAlreadyActed() {
        when(taskMapper.selectCount(any())).thenReturn(1L);

        assertThatThrownBy(() -> service.withdraw(INSTANCE_ID, "撤回"))
                .isInstanceOf(BusinessException.class)
                .hasMessageContaining("已有任务处理结果");
        verify(runtimeService, never()).deleteProcessInstance(anyString(), anyString());
    }

    @Test
    @DisplayName("发起人撤回成功：取消待办、写 WITHDRAW 与完成事件")
    void withdrawSucceedsForInitiator() {
        ProcessTask pending = new ProcessTask();
        pending.setId(11L);
        pending.setStatus("PENDING");
        when(taskMapper.selectCount(any())).thenReturn(0L);
        when(taskMapper.selectList(any())).thenReturn(List.of(pending));

        service.withdraw(INSTANCE_ID, "不需要了");

        assertThat(instance.getStatus()).isEqualTo("WITHDRAWN");
        assertThat(instance.getResult()).isNull();
        assertThat(instance.getEndedAt()).isNotNull();
        assertThat(pending.getStatus()).isEqualTo("CANCELLED");
        verify(runtimeService).deleteProcessInstance("pi-1", "不需要了");
        verify(crossOrgGrantManager).revokeIfNeeded(instance, definition);
        verify(actionRecorder).record(eq(instance), isNull(), eq("WITHDRAW"), eq("approve"), eq(USER), eq(1L),
                eq("不需要了"), isNull(), any());
        verify(actionRecorder).emitCompleted(eq(instance), eq(USER), eq("不需要了"), any());
    }
}
