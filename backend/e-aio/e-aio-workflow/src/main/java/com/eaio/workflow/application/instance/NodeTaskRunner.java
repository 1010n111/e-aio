package com.eaio.workflow.application.instance;

import java.time.Instant;
import java.util.ArrayList;
import java.util.List;

import com.baomidou.mybatisplus.core.conditions.query.LambdaQueryWrapper;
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
import org.flowable.common.engine.api.FlowableException;
import org.flowable.engine.ProcessEngine;
import org.springframework.beans.factory.ObjectProvider;
import org.springframework.boot.autoconfigure.condition.ConditionalOnProperty;
import org.springframework.dao.DuplicateKeyException;
import org.springframework.stereotype.Component;

@Component
@ConditionalOnProperty(name = "spring.datasource.url")
public class NodeTaskRunner {

    public record AssignmentDetail(String nodeKey, String assigneeType, List<Long> candidates, List<Long> excluded,
            List<CrossOrgGrantManager.GrantInfo> grants) {
    }

    public record TaskCreationResult(List<ProcessTask> tasks, List<AssignmentDetail> assignments) {
    }

    private final ProcessNodeMapper nodeMapper;
    private final ProcessTaskMapper taskMapper;
    private final IdGenerator idGenerator;
    private final AssigneeResolver assigneeResolver;
    private final CrossOrgGrantManager crossOrgGrantManager;
    private final ObjectProvider<ProcessEngine> processEngineProvider;
    private final ObjectProvider<DirectoryApi> directoryApiProvider;

    public NodeTaskRunner(ProcessNodeMapper nodeMapper, ProcessTaskMapper taskMapper, IdGenerator idGenerator,
            AssigneeResolver assigneeResolver, CrossOrgGrantManager crossOrgGrantManager,
            ObjectProvider<ProcessEngine> processEngineProvider, ObjectProvider<DirectoryApi> directoryApiProvider) {
        this.nodeMapper = nodeMapper;
        this.taskMapper = taskMapper;
        this.idGenerator = idGenerator;
        this.assigneeResolver = assigneeResolver;
        this.crossOrgGrantManager = crossOrgGrantManager;
        this.processEngineProvider = processEngineProvider;
        this.directoryApiProvider = directoryApiProvider;
    }

    public TaskCreationResult createActiveTasks(ProcessInstance instance, ProcessDefinition definition,
            Long operatorId) {
        ProcessEngine engine = processEngineProvider.getIfAvailable();
        if (engine == null) {
            throw new BusinessException(WorkflowErrorCode.WF_FLOWABLE_ERROR, "流程引擎未就绪");
        }
        List<org.flowable.task.api.Task> flowableTasks;
        try {
            flowableTasks = engine.getTaskService().createTaskQuery()
                    .processInstanceId(instance.getFlowableInstanceId())
                    .orderByTaskCreateTime().asc()
                    .list();
        } catch (FlowableException ex) {
            throw new BusinessException(WorkflowErrorCode.WF_FLOWABLE_ERROR, ex);
        }
        List<ProcessTask> created = new ArrayList<>();
        List<AssignmentDetail> assignments = new ArrayList<>();
        Instant now = Instant.now();
        DirectoryApi directoryApi = directoryApiProvider.getIfAvailable();
        for (org.flowable.task.api.Task flowableTask : flowableTasks) {
            String nodeKey = flowableTask.getTaskDefinitionKey();
            ProcessNode node = nodeMapper.selectOne(new LambdaQueryWrapper<ProcessNode>()
                    .eq(ProcessNode::getDefinitionId, instance.getDefinitionId())
                    .eq(ProcessNode::getNodeKey, nodeKey)
                    .last("LIMIT 1"));
            if (node == null) {
                throw new BusinessException(WorkflowErrorCode.WF_NO_ELIGIBLE_APPROVER,
                        "流程节点定义缺失: " + nodeKey);
            }
            AssigneeResolver.Resolution resolution = assigneeResolver.resolveDetailed(instance, node);
            List<Long> assignees = resolution.assigned();
            String nodeName = node.getNodeName() == null || node.getNodeName().isBlank()
                    ? flowableTask.getName() : node.getNodeName();
            List<CrossOrgGrantManager.GrantInfo> grants = new ArrayList<>();
            for (Long assigneeId : assignees) {
                CrossOrgGrantManager.GrantInfo grant = crossOrgGrantManager.grantIfNeeded(instance, definition,
                        assigneeId);
                if (grant != null) {
                    grants.add(grant);
                }
            }
            for (Long assigneeId : assignees) {
                ProcessTask task = new ProcessTask();
                task.setId(idGenerator.nextId());
                task.setInstanceId(instance.getId());
                task.setFlowableTaskId(flowableTask.getId());
                task.setNodeKey(nodeKey);
                task.setNodeName(nodeName);
                task.setAssigneeId(assigneeId);
                task.setAssigneeOrgId(directoryApi == null ? null : directoryApi.getUserPrimaryOrgId(assigneeId));
                task.setStatus("PENDING");
                if (node.getTimeoutSeconds() != null && node.getTimeoutSeconds() > 0) {
                    task.setDueAt(now.plusSeconds(node.getTimeoutSeconds()));
                }
                task.setRemindCount(0);
                task.setEscalationLevel(0);
                task.setCreatedAt(now);
                task.setCreatedBy(operatorId);
                task.setUpdatedAt(now);
                task.setUpdatedBy(operatorId);
                task.setVersion(0);
                task.setDeleted(false);
                try {
                    taskMapper.insert(task);
                    created.add(task);
                } catch (DuplicateKeyException ignored) {
                    continue;
                }
            }
            assignments.add(new AssignmentDetail(nodeKey, resolution.assigneeType(), resolution.candidates(),
                    resolution.excluded(), grants));
        }
        return new TaskCreationResult(created, assignments);
    }
}
