package com.eaio.workflow.application.instance;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyLong;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

import java.time.Instant;
import java.util.List;

import com.eaio.common.exception.BusinessException;
import com.eaio.common.id.IdGenerator;
import com.eaio.iam.api.DirectoryApi;
import com.eaio.workflow.api.WorkflowErrorCode;
import com.eaio.workflow.domain.definition.ProcessDefinition;
import com.eaio.workflow.domain.definition.ProcessNode;
import com.eaio.workflow.domain.instance.ProcessInstance;
import com.eaio.workflow.domain.instance.ProcessTask;
import com.eaio.workflow.infrastructure.persistence.mapper.ProcessNodeMapper;
import com.eaio.workflow.infrastructure.persistence.mapper.ProcessTaskMapper;
import org.flowable.engine.ProcessEngine;
import org.flowable.engine.TaskService;
import org.flowable.task.api.TaskQuery;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.mockito.ArgumentCaptor;
import org.springframework.beans.factory.ObjectProvider;

class NodeTaskRunnerTest {

    private final ProcessNodeMapper nodeMapper = mock(ProcessNodeMapper.class);
    private final ProcessTaskMapper taskMapper = mock(ProcessTaskMapper.class);
    private final IdGenerator idGenerator = mock(IdGenerator.class);
    private final AssigneeResolver assigneeResolver = mock(AssigneeResolver.class);
    private final CrossOrgGrantManager grantManager = mock(CrossOrgGrantManager.class);
    private final ObjectProvider<ProcessEngine> engineProvider = mock(ObjectProvider.class);
    private final ObjectProvider<DirectoryApi> directoryProvider = mock(ObjectProvider.class);
    private final ProcessEngine engine = mock(ProcessEngine.class);
    private final TaskService taskService = mock(TaskService.class);
    private final TaskQuery taskQuery = mock(TaskQuery.class);
    private final DirectoryApi directoryApi = mock(DirectoryApi.class);
    private final NodeTaskRunner runner = new NodeTaskRunner(nodeMapper, taskMapper, idGenerator,
            assigneeResolver, grantManager, engineProvider, directoryProvider);

    private ProcessInstance instance;
    private ProcessDefinition definition;
    private ProcessNode node;

    @BeforeEach
    void setUp() {
        when(engineProvider.getIfAvailable()).thenReturn(engine);
        when(engine.getTaskService()).thenReturn(taskService);
        when(taskService.createTaskQuery()).thenReturn(taskQuery);
        when(taskQuery.processInstanceId("pi-1")).thenReturn(taskQuery);
        when(taskQuery.orderByTaskCreateTime()).thenReturn(taskQuery);
        when(taskQuery.asc()).thenReturn(taskQuery);
        org.flowable.task.api.Task flowableTask = mock(org.flowable.task.api.Task.class);
        when(flowableTask.getTaskDefinitionKey()).thenReturn("approve");
        when(flowableTask.getId()).thenReturn("ft-1");
        when(flowableTask.getName()).thenReturn("审批");
        when(taskQuery.list()).thenReturn(List.of(flowableTask));
        when(directoryProvider.getIfAvailable()).thenReturn(directoryApi);
        when(directoryApi.getUserPrimaryOrgId(anyLong())).thenReturn(2L);
        when(idGenerator.nextId()).thenReturn(100L, 101L);

        instance = new ProcessInstance();
        instance.setId(1L);
        instance.setDefinitionId(5L);
        instance.setFlowableInstanceId("pi-1");
        instance.setOrgId(10L);
        instance.setBizId("9001");
        definition = new ProcessDefinition();
        definition.setId(5L);
        definition.setBizResourceCode("finance:payment");
        node = new ProcessNode();
        node.setDefinitionId(5L);
        node.setNodeKey("approve");
        node.setNodeName("审批");
        when(nodeMapper.selectOne(any())).thenReturn(node);
    }

    @Test
    void activationRecordsCrossOrgGrantsInAssignmentDetail() {
        when(assigneeResolver.resolveDetailed(instance, node))
                .thenReturn(new AssigneeResolver.Resolution("ROLE", List.of(7L), List.of()));
        CrossOrgGrantManager.GrantInfo grant = new CrossOrgGrantManager.GrantInfo(55L, 7L,
                "APPROVAL_CROSS_ORG", "finance:payment", "9001", List.of(10L),
                Instant.now(), Instant.now().plusSeconds(86400));
        when(grantManager.grantIfNeeded(instance, definition, 7L)).thenReturn(grant);

        NodeTaskRunner.TaskCreationResult result = runner.createActiveTasks(instance, definition, 1L);

        assertThat(result.tasks()).hasSize(1);
        assertThat(result.assignments()).hasSize(1);
        assertThat(result.assignments().get(0).grants()).containsExactly(grant);
        assertThat(result.tasks().get(0).getAssigneeOrgId()).isEqualTo(2L);
        verify(taskMapper).insert(any(ProcessTask.class));
    }

    @Test
    void grantFailureBlocksTaskActivation() {
        when(assigneeResolver.resolveDetailed(instance, node))
                .thenReturn(new AssigneeResolver.Resolution("ROLE", List.of(7L, 8L), List.of()));
        CrossOrgGrantManager.GrantInfo grant = new CrossOrgGrantManager.GrantInfo(55L, 7L,
                "APPROVAL_CROSS_ORG", "finance:payment", "9001", List.of(10L),
                Instant.now(), Instant.now().plusSeconds(86400));
        when(grantManager.grantIfNeeded(instance, definition, 7L)).thenReturn(grant);
        when(grantManager.grantIfNeeded(instance, definition, 8L))
                .thenThrow(new BusinessException(WorkflowErrorCode.WF_CROSS_ORG_GRANT_FAILED, "授权服务不可用"));

        assertThatThrownBy(() -> runner.createActiveTasks(instance, definition, 1L))
                .isInstanceOf(BusinessException.class)
                .satisfies(ex -> assertThat(((BusinessException) ex).getCode()).isEqualTo(23023));
        verify(taskMapper, never()).insert(any(ProcessTask.class));
    }

    @Test
    void activationSetsDueAtFromNodeTimeoutSeconds() {
        node.setTimeoutSeconds(3600);
        when(assigneeResolver.resolveDetailed(instance, node))
                .thenReturn(new AssigneeResolver.Resolution("ROLE", List.of(7L), List.of()));

        NodeTaskRunner.TaskCreationResult result = runner.createActiveTasks(instance, definition, 1L);

        ArgumentCaptor<ProcessTask> inserted = ArgumentCaptor.forClass(ProcessTask.class);
        verify(taskMapper).insert(inserted.capture());
        ProcessTask task = inserted.getValue();
        assertThat(task.getDueAt()).isNotNull();
        assertThat(task.getDueAt()).isEqualTo(task.getCreatedAt().plusSeconds(3600));
        assertThat(result.tasks()).containsExactly(task);
    }
}
