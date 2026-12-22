package com.eaio.workflow.application.instance;

import java.time.Duration;
import java.time.Instant;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.HashMap;
import java.util.LinkedHashMap;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;

import com.baomidou.mybatisplus.core.conditions.query.LambdaQueryWrapper;
import com.baomidou.mybatisplus.extension.plugins.pagination.Page;
import com.eaio.audit.api.AuditAction;
import com.eaio.audit.api.AuditLog;
import com.eaio.common.api.ErrorCode;
import com.eaio.common.api.PageResult;
import com.eaio.common.exception.BusinessException;
import com.eaio.common.id.IdGenerator;
import com.eaio.common.json.JsonUtils;
import com.eaio.iam.api.DirectoryApi;
import com.eaio.iam.api.SoDCheckApi;
import com.eaio.iam.api.TenantCtxProvider;
import com.eaio.iam.api.UserApi;
import com.eaio.iam.api.dto.TenantContext;
import com.eaio.platform.api.NoticeApi;
import com.eaio.platform.api.dto.NoticePublishCmd;
import com.eaio.workflow.api.TaskApi;
import com.eaio.workflow.api.WorkflowErrorCode;
import com.eaio.workflow.api.dto.DefStatDTO;
import com.eaio.workflow.api.dto.TaskAddSignCmd;
import com.eaio.workflow.api.dto.TaskCompleteCmd;
import com.eaio.workflow.api.dto.TaskCompleteResult;
import com.eaio.workflow.api.dto.TaskDTO;
import com.eaio.workflow.api.dto.TaskQuery;
import com.eaio.workflow.api.dto.TaskStatsDTO;
import com.eaio.workflow.api.dto.TaskStatsQuery;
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
import org.flowable.common.engine.api.FlowableException;
import org.flowable.engine.ProcessEngine;
import org.springframework.beans.factory.ObjectProvider;
import org.springframework.boot.autoconfigure.condition.ConditionalOnProperty;
import org.springframework.dao.DuplicateKeyException;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

@Service
@ConditionalOnProperty(name = "spring.datasource.url")
public class TaskAppService implements TaskApi {

    private static final String PENDING = "PENDING";
    private static final String TASK_COMPLETED = "COMPLETED";
    private static final String TASK_CANCELLED = "CANCELLED";
    private static final String RUNNING = "RUNNING";
    private static final String COMPLETED = "COMPLETED";
    private static final String TERMINATED = "TERMINATED";
    private static final String APPROVE = "APPROVE";
    private static final String REJECT = "REJECT";
    private static final String TRANSFER = "TRANSFER";
    private static final String ADD_SIGN = "ADD_SIGN";
    private static final String URGE = "URGE";
    private static final String ANY = "ANY";
    private static final String ALL = "ALL";
    private static final String NONE = "NONE";
    private static final String USER_TASK = "USER_TASK";
    private static final int MAX_COMMENT_LENGTH = 1000;
    private static final int MAX_PAGE_SIZE = 200;
    private static final int MAX_NOTICE_TITLE_LENGTH = 200;
    private static final Duration URGE_INTERVAL = Duration.ofMinutes(10);

    private final ProcessTaskMapper taskMapper;
    private final ProcessInstanceMapper instanceMapper;
    private final ProcessNodeMapper nodeMapper;
    private final ProcessDefinitionMapper definitionMapper;
    private final IdGenerator idGenerator;
    private final TenantCtxProvider tenantCtxProvider;
    private final ObjectProvider<ProcessEngine> processEngineProvider;
    private final ObjectProvider<DirectoryApi> directoryApiProvider;
    private final ObjectProvider<SoDCheckApi> sodCheckApiProvider;
    private final ObjectProvider<UserApi> userApiProvider;
    private final WorkflowAccessChecker accessChecker;
    private final NodeTaskRunner nodeTaskRunner;
    private final CrossOrgGrantManager crossOrgGrantManager;
    private final WorkflowActionRecorder actionRecorder;
    private final FormDataService formDataService;
    private final ObjectProvider<NoticeApi> noticeApiProvider;

    public TaskAppService(ProcessTaskMapper taskMapper, ProcessInstanceMapper instanceMapper,
            ProcessNodeMapper nodeMapper, ProcessDefinitionMapper definitionMapper, IdGenerator idGenerator,
            TenantCtxProvider tenantCtxProvider, ObjectProvider<ProcessEngine> processEngineProvider,
            ObjectProvider<DirectoryApi> directoryApiProvider, ObjectProvider<SoDCheckApi> sodCheckApiProvider,
            ObjectProvider<UserApi> userApiProvider, WorkflowAccessChecker accessChecker,
            NodeTaskRunner nodeTaskRunner, CrossOrgGrantManager crossOrgGrantManager,
            WorkflowActionRecorder actionRecorder, FormDataService formDataService,
            ObjectProvider<NoticeApi> noticeApiProvider) {
        this.taskMapper = taskMapper;
        this.instanceMapper = instanceMapper;
        this.nodeMapper = nodeMapper;
        this.definitionMapper = definitionMapper;
        this.idGenerator = idGenerator;
        this.tenantCtxProvider = tenantCtxProvider;
        this.processEngineProvider = processEngineProvider;
        this.directoryApiProvider = directoryApiProvider;
        this.sodCheckApiProvider = sodCheckApiProvider;
        this.userApiProvider = userApiProvider;
        this.accessChecker = accessChecker;
        this.nodeTaskRunner = nodeTaskRunner;
        this.crossOrgGrantManager = crossOrgGrantManager;
        this.actionRecorder = actionRecorder;
        this.formDataService = formDataService;
        this.noticeApiProvider = noticeApiProvider;
    }

    @Override
    @Transactional(readOnly = true)
    public PageResult<TaskDTO> getPending(TaskQuery query) {
        return queryTasks(query, true);
    }

    @Override
    @Transactional(readOnly = true)
    public PageResult<TaskDTO> getDone(TaskQuery query) {
        return queryTasks(query, false);
    }

    @Override
    @Transactional(readOnly = true)
    public List<TaskDTO> getByInstance(long instanceId) {
        TenantContext ctx = tenantCtxProvider.require();
        ProcessInstance instance = instanceMapper.selectById(instanceId);
        if (instance == null) {
            throw new BusinessException(WorkflowErrorCode.WF_INSTANCE_NOT_FOUND, "流程实例不存在: " + instanceId);
        }
        boolean allPermitted = accessChecker.hasTaskAllAuthority() || accessChecker.hasInstanceAllAuthority();
        accessChecker.requireInstanceVisible(instance, ctx, allPermitted);
        List<ProcessTask> tasks = taskMapper.selectList(new LambdaQueryWrapper<ProcessTask>()
                .eq(ProcessTask::getInstanceId, instanceId)
                .orderByAsc(ProcessTask::getCreatedAt).orderByAsc(ProcessTask::getId));
        List<TaskDTO> result = new ArrayList<>(tasks.size());
        for (ProcessTask task : tasks) {
            result.add(toDto(task, instance));
        }
        return result;
    }

    @Override
    @Transactional(readOnly = true)
    public TaskDTO get(long taskId) {
        TenantContext ctx = tenantCtxProvider.require();
        ProcessTask task = taskMapper.selectById(taskId);
        if (task == null) {
            throw new BusinessException(WorkflowErrorCode.WF_TASK_NOT_FOUND, "任务不存在: " + taskId);
        }
        ProcessInstance instance = instanceMapper.selectById(task.getInstanceId());
        accessChecker.requireTaskVisible(task, instance, ctx);
        return toDto(task, instance);
    }

    @Override
    @Transactional(rollbackFor = Exception.class)
    @AuditLog(module = "workflow", action = AuditAction.UPDATE, objectType = "workflow_task",
            objectId = "#cmd.taskId()", actionExpression = "#cmd.action().name()",
            summary = "'处理流程任务 ' + #cmd.taskId()")
    public TaskCompleteResult complete(TaskCompleteCmd cmd) {
        TenantContext ctx = tenantCtxProvider.require();
        if (cmd == null || cmd.taskId() == null || cmd.action() == null) {
            throw new BusinessException(ErrorCode.PARAM_INVALID, "任务处理命令不完整");
        }
        String action = cmd.action().name();
        if (!APPROVE.equals(action) && !REJECT.equals(action)) {
            throw new BusinessException(ErrorCode.PARAM_INVALID, "不支持的任务动作: " + action);
        }
        if (cmd.comment() != null && cmd.comment().length() > MAX_COMMENT_LENGTH) {
            throw new BusinessException(ErrorCode.PARAM_INVALID, "comment 过长");
        }
        ProcessTask task = requireTask(cmd.taskId());
        ProcessInstance instance = lockInstance(task.getInstanceId());
        lockTask(cmd.taskId());
        task = requireTask(cmd.taskId());
        if (!PENDING.equals(task.getStatus())) {
            throw new BusinessException(WorkflowErrorCode.WF_TASK_STATE_CONFLICT, "任务已处理: " + task.getStatus());
        }
        if (!Long.valueOf(ctx.userId()).equals(task.getAssigneeId())) {
            throw new BusinessException(WorkflowErrorCode.WF_TASK_NOT_ASSIGNEE, "非当前办理人");
        }
        if (cmd.version() != null && !cmd.version().equals(task.getVersion())) {
            throw new BusinessException(WorkflowErrorCode.WF_TASK_STATE_CONFLICT, "任务版本冲突");
        }
        if (!RUNNING.equals(instance.getStatus())) {
            throw new BusinessException(WorkflowErrorCode.WF_INSTANCE_STATE_INVALID,
                    "实例状态不允许处理任务: " + instance.getStatus());
        }
        Instant now = Instant.now();
        if (APPROVE.equals(action)) {
            return approve(cmd, task, instance, ctx, now);
        }
        return reject(cmd, task, instance, ctx, now);
    }

    private TaskCompleteResult approve(TaskCompleteCmd cmd, ProcessTask task, ProcessInstance instance,
            TenantContext ctx, Instant now) {
        ProcessDefinition definition = definitionMapper.selectById(instance.getDefinitionId());
        CrossOrgGrantManager.GrantInfo grant = crossOrgGrantManager.grantIfNeeded(instance, definition,
                ctx.userId());
        ProcessNode node = findNode(instance, task.getNodeKey());
        String mode = node == null || node.getMultiInstanceMode() == null
                ? NONE : node.getMultiInstanceMode();
        Instant taskCreatedAt = task.getCreatedAt() == null ? Instant.EPOCH : task.getCreatedAt();
        boolean waitForAll = ALL.equals(mode)
                || (NONE.equals(mode) && actionRecorder.existsAction(instance.getId(), task.getNodeKey(),
                        ADD_SIGN, taskCreatedAt));
        Map<String, Object> newVariables = buildVariables(cmd.variables(), null);
        ProcessEngine engine = requireEngine();
        Map<String, Object> merged = new LinkedHashMap<>();
        try {
            Map<String, Object> runtimeVariables = engine.getRuntimeService()
                    .getVariables(instance.getFlowableInstanceId());
            if (runtimeVariables != null) {
                merged.putAll(runtimeVariables);
            }
        } catch (FlowableException ex) {
            throw new BusinessException(WorkflowErrorCode.WF_FLOWABLE_ERROR, ex);
        }
        merged.putAll(newVariables);
        FormDataService.FormSubmission formSubmission = formDataService.prepare(definition.getId(),
                task.getNodeKey(), cmd.formData(), merged);
        if (formSubmission != null) {
            formDataService.mergeVariables(merged, formSubmission);
            newVariables.putAll(formSubmission.flattened());
            formDataService.save(instance.getId(), task.getNodeKey(), formSubmission, ctx.userId(), now);
        } else if (cmd.formData() != null) {
            Map<String, Object> legacyForm = buildVariables(Map.of(), cmd.formData());
            merged.putAll(legacyForm);
            newVariables.putAll(legacyForm);
        }
        finishTask(task, APPROVE, ctx.userId(), now);
        if (waitForAll) {
            List<ProcessTask> pending = pendingNodeTasks(instance.getId(), task.getFlowableTaskId(),
                    task.getId());
            if (!pending.isEmpty()) {
                if (!newVariables.isEmpty()) {
                    try {
                        engine.getRuntimeService().setVariables(instance.getFlowableInstanceId(),
                                newVariables);
                    } catch (FlowableException ex) {
                        throw new BusinessException(WorkflowErrorCode.WF_FLOWABLE_ERROR, ex);
                    }
                }
                Map<String, Object> detail = actionDetail(cmd);
                detail.put("pendingTasks", pending.size());
                if (formSubmission != null) {
                    detail.put("formTemplateId", formSubmission.templateId());
                    detail.put("formVersion", formSubmission.templateVersion());
                }
                if (grant != null) {
                    detail.put("grant", grant);
                }
                actionRecorder.record(instance, task.getId(), APPROVE, task.getNodeKey(), ctx.userId(),
                        ctx.orgId(), cmd.comment(), detail, now);
                return new TaskCompleteResult(instance.getId(), task.getId(), false, instance.getStatus(),
                        null);
            }
        }
        GatewayRouter.RouteResult route = GatewayRouter.routeAfter(definition, task.getNodeKey(), merged);
        Map<String, Object> variables = new LinkedHashMap<>(newVariables);
        variables.putAll(route.variables());
        try {
            engine.getTaskService().complete(task.getFlowableTaskId(), variables);
        } catch (FlowableException ex) {
            throw new BusinessException(WorkflowErrorCode.WF_FLOWABLE_ERROR, ex);
        }
        cancelSiblingTasks(instance.getId(), task.getFlowableTaskId(), task.getId(), ctx.userId(), now);
        NodeTaskRunner.TaskCreationResult taskBatch = nodeTaskRunner.createActiveTasks(instance, definition,
                ctx.userId());
        Map<String, Object> detail = actionDetail(cmd);
        if (formSubmission != null) {
            detail.put("formTemplateId", formSubmission.templateId());
            detail.put("formVersion", formSubmission.templateVersion());
        }
        detail.put("route", route.decisions());
        if (grant != null) {
            detail.put("grant", grant);
        }
        if (!taskBatch.assignments().isEmpty()) {
            detail.put("assignments", taskBatch.assignments());
        }
        actionRecorder.record(instance, task.getId(), APPROVE, task.getNodeKey(), ctx.userId(), ctx.orgId(),
                cmd.comment(), detail, now);
        List<ProcessTask> nextTasks = taskBatch.tasks();
        if (nextTasks.isEmpty()) {
            instance.setStatus(COMPLETED);
            instance.setResult("APPROVED");
            instance.setEndedAt(now);
            instance.setUpdatedAt(now);
            instance.setUpdatedBy(ctx.userId());
            instanceMapper.updateById(instance);
            crossOrgGrantManager.revokeIfNeeded(instance, definition);
            actionRecorder.record(instance, null, "COMPLETE", task.getNodeKey(), ctx.userId(), ctx.orgId(),
                    null, null, now);
            actionRecorder.emitCompleted(instance, ctx.userId(), null, now);
            return new TaskCompleteResult(instance.getId(), task.getId(), true, COMPLETED, "APPROVED");
        }
        ProcessTask first = nextTasks.get(0);
        instance.setCurrentNodeKey(first.getNodeKey());
        instance.setCurrentNodeName(first.getNodeName());
        instance.setUpdatedAt(now);
        instance.setUpdatedBy(ctx.userId());
        instanceMapper.updateById(instance);
        return new TaskCompleteResult(instance.getId(), task.getId(), false, instance.getStatus(), null);
    }

    private TaskCompleteResult reject(TaskCompleteCmd cmd, ProcessTask task, ProcessInstance instance,
            TenantContext ctx, Instant now) {
        ProcessDefinition definition = definitionMapper.selectById(instance.getDefinitionId());
        ProcessEngine engine = requireEngine();
        try {
            engine.getRuntimeService().deleteProcessInstance(instance.getFlowableInstanceId(),
                    cmd.comment() == null || cmd.comment().isBlank() ? "rejected" : cmd.comment());
        } catch (FlowableException ex) {
            throw new BusinessException(WorkflowErrorCode.WF_FLOWABLE_ERROR, ex);
        }
        finishTask(task, REJECT, ctx.userId(), now);
        cancelSiblingTasks(instance.getId(), null, task.getId(), ctx.userId(), now);
        actionRecorder.record(instance, task.getId(), REJECT, task.getNodeKey(), ctx.userId(), ctx.orgId(),
                cmd.comment(), actionDetail(cmd), now);
        instance.setStatus(TERMINATED);
        instance.setResult("REJECTED");
        instance.setEndedAt(now);
        instance.setUpdatedAt(now);
        instance.setUpdatedBy(ctx.userId());
        instanceMapper.updateById(instance);
        crossOrgGrantManager.revokeIfNeeded(instance, definition);
        actionRecorder.emitCompleted(instance, ctx.userId(), cmd.comment(), now);
        return new TaskCompleteResult(instance.getId(), task.getId(), true, TERMINATED, "REJECTED");
    }

    @Override
    @Transactional(rollbackFor = Exception.class)
    @AuditLog(module = "workflow", action = AuditAction.UPDATE, objectType = "workflow_task",
            objectId = "#cmd.taskId()", summary = "'转办流程任务 ' + #cmd.taskId()")
    public void transfer(TaskTransferCmd cmd) {
        TenantContext ctx = tenantCtxProvider.require();
        if (cmd == null || cmd.taskId() == null || cmd.targetUserId() == null) {
            throw new BusinessException(ErrorCode.PARAM_INVALID, "转办命令不完整");
        }
        ProcessTask task = requireTask(cmd.taskId());
        ProcessInstance instance = lockInstance(task.getInstanceId());
        lockTask(cmd.taskId());
        task = requireTask(cmd.taskId());
        requirePendingAndAssigneeOrAdmin(task, cmd.version(), ctx);
        if (!RUNNING.equals(instance.getStatus())) {
            throw new BusinessException(WorkflowErrorCode.WF_INSTANCE_STATE_INVALID, "实例状态不允许转办");
        }
        if (cmd.targetUserId().equals(task.getAssigneeId())) {
            throw new BusinessException(WorkflowErrorCode.WF_TRANSFER_TARGET_INVALID, "转办目标不能是当前办理人");
        }
        ensureTargetNotPending(instance.getId(), task.getNodeKey(), task.getId(), cmd.targetUserId(),
                WorkflowErrorCode.WF_TRANSFER_TARGET_INVALID, "转办目标已在当前节点待办中");
        requireAssignableTarget(instance, task.getNodeKey(), cmd.targetUserId(), "转办");
        ProcessDefinition definition = definitionMapper.selectById(instance.getDefinitionId());
        CrossOrgGrantManager.GrantInfo grant = crossOrgGrantManager.grantIfNeeded(instance, definition,
                cmd.targetUserId());
        Long targetOrg = directoryApiProvider.getIfAvailable() == null ? null
                : directoryApiProvider.getIfAvailable().getUserPrimaryOrgId(cmd.targetUserId());
        Instant now = Instant.now();
        Long fromUser = task.getAssigneeId();
        task.setAssigneeId(cmd.targetUserId());
        task.setAssigneeOrgId(targetOrg);
        task.setUpdatedAt(now);
        task.setUpdatedBy(ctx.userId());
        try {
            requireEngine().getTaskService().setAssignee(task.getFlowableTaskId(),
                    String.valueOf(cmd.targetUserId()));
        } catch (FlowableException ex) {
            throw new BusinessException(WorkflowErrorCode.WF_FLOWABLE_ERROR, ex);
        }
        if (taskMapper.updateById(task) == 0) {
            throw new BusinessException(WorkflowErrorCode.WF_TASK_STATE_CONFLICT, "任务状态冲突");
        }
        Map<String, Object> detail = new LinkedHashMap<>();
        detail.put("from", fromUser);
        detail.put("to", cmd.targetUserId());
        if (grant != null) {
            detail.put("grant", grant);
        }
        actionRecorder.record(instance, task.getId(), TRANSFER, task.getNodeKey(), ctx.userId(), ctx.orgId(),
                cmd.comment(), detail, now);
    }

    @Override
    @Transactional(rollbackFor = Exception.class)
    @AuditLog(module = "workflow", action = AuditAction.UPDATE, objectType = "workflow_task",
            objectId = "#cmd.taskId()", summary = "'加签流程任务 ' + #cmd.taskId()")
    public void addSign(TaskAddSignCmd cmd) {
        TenantContext ctx = tenantCtxProvider.require();
        if (cmd == null || cmd.taskId() == null || cmd.userId() == null) {
            throw new BusinessException(ErrorCode.PARAM_INVALID, "加签命令不完整");
        }
        ProcessTask task = requireTask(cmd.taskId());
        ProcessInstance instance = lockInstance(task.getInstanceId());
        lockTask(cmd.taskId());
        task = requireTask(cmd.taskId());
        requirePendingAndAssignee(task, cmd.version(), ctx);
        if (!RUNNING.equals(instance.getStatus())) {
            throw new BusinessException(WorkflowErrorCode.WF_INSTANCE_STATE_INVALID, "实例状态不允许加签");
        }
        ProcessNode node = findNode(instance, task.getNodeKey());
        if (node == null || (node.getNodeType() != null && !USER_TASK.equals(node.getNodeType()))) {
            throw new BusinessException(WorkflowErrorCode.WF_ADD_SIGN_NOT_ALLOWED,
                    "当前节点不允许加签: " + task.getNodeKey());
        }
        ensureTargetNotPending(instance.getId(), task.getNodeKey(), null, cmd.userId(),
                WorkflowErrorCode.WF_TASK_STATE_CONFLICT, "该用户已在当前节点待办中");
        requireAssignableTarget(instance, task.getNodeKey(), cmd.userId(), "加签");
        ProcessDefinition definition = definitionMapper.selectById(instance.getDefinitionId());
        CrossOrgGrantManager.GrantInfo grant = crossOrgGrantManager.grantIfNeeded(instance, definition,
                cmd.userId());
        DirectoryApi directoryApi = directoryApiProvider.getIfAvailable();
        Instant now = Instant.now();
        ProcessTask added = new ProcessTask();
        added.setId(idGenerator.nextId());
        added.setInstanceId(instance.getId());
        added.setFlowableTaskId(task.getFlowableTaskId());
        added.setNodeKey(task.getNodeKey());
        added.setNodeName(task.getNodeName());
        added.setAssigneeId(cmd.userId());
        added.setAssigneeOrgId(directoryApi == null ? null : directoryApi.getUserPrimaryOrgId(cmd.userId()));
        added.setStatus(PENDING);
        added.setRemindCount(0);
        added.setEscalationLevel(0);
        added.setCreatedAt(now);
        added.setCreatedBy(ctx.userId());
        added.setUpdatedAt(now);
        added.setUpdatedBy(ctx.userId());
        added.setVersion(0);
        added.setDeleted(false);
        try {
            taskMapper.insert(added);
        } catch (DuplicateKeyException ex) {
            throw new BusinessException(WorkflowErrorCode.WF_TASK_STATE_CONFLICT, "该用户已在当前节点待办中");
        }
        Map<String, Object> detail = new LinkedHashMap<>();
        detail.put("userId", cmd.userId());
        if (grant != null) {
            detail.put("grant", grant);
        }
        actionRecorder.record(instance, task.getId(), ADD_SIGN, task.getNodeKey(), ctx.userId(), ctx.orgId(),
                cmd.comment(), detail, now);
    }

    @Override
    @Transactional(rollbackFor = Exception.class)
    @AuditLog(module = "workflow", action = AuditAction.UPDATE, objectType = "workflow_task",
            objectId = "#taskId", summary = "'催办流程任务 ' + #taskId")
    public void urge(long taskId) {
        TenantContext ctx = tenantCtxProvider.require();
        ProcessTask task = requireTask(taskId);
        ProcessInstance instance = lockInstance(task.getInstanceId());
        lockTask(taskId);
        task = requireTask(taskId);
        List<ProcessTask> instanceTasks = taskMapper.selectList(new LambdaQueryWrapper<ProcessTask>()
                .eq(ProcessTask::getInstanceId, instance.getId()));
        boolean allowed = ctx.superAdmin()
                || Long.valueOf(ctx.userId()).equals(instance.getInitiatorId())
                || Long.valueOf(ctx.userId()).equals(task.getAssigneeId())
                || accessChecker.hasTaskAllAuthority()
                || (accessChecker.hasInstanceAllAuthority()
                        && accessChecker.orgInSubtree(instance.getOrgId(), ctx))
                || instanceTasks.stream()
                        .anyMatch(item -> Long.valueOf(ctx.userId()).equals(item.getAssigneeId()));
        if (!allowed) {
            throw new BusinessException(ErrorCode.FORBIDDEN, "无权催办该任务");
        }
        if (!RUNNING.equals(instance.getStatus())) {
            throw new BusinessException(WorkflowErrorCode.WF_INSTANCE_STATE_INVALID,
                    "实例状态不允许催办: " + instance.getStatus());
        }
        if (!PENDING.equals(task.getStatus())) {
            throw new BusinessException(WorkflowErrorCode.WF_TASK_STATE_CONFLICT, "任务已处理");
        }
        Instant now = Instant.now();
        if (actionRecorder.hasRecentAction(taskId, URGE, now.minus(URGE_INTERVAL))
                || (task.getLastRemindedAt() != null
                        && task.getLastRemindedAt().plus(URGE_INTERVAL).isAfter(now))) {
            throw new BusinessException(WorkflowErrorCode.WF_URGE_TOO_FREQUENT, "10 分钟内已催办");
        }
        task.setRemindCount((task.getRemindCount() == null ? 0 : task.getRemindCount()) + 1);
        task.setLastRemindedAt(now);
        task.setUpdatedAt(now);
        task.setUpdatedBy(ctx.userId());
        if (taskMapper.updateById(task) == 0) {
            throw new BusinessException(WorkflowErrorCode.WF_TASK_STATE_CONFLICT, "任务状态冲突");
        }
        List<Long> pendingAssignees = instanceTasks.stream()
                .filter(item -> PENDING.equals(item.getStatus()))
                .map(ProcessTask::getAssigneeId)
                .filter(java.util.Objects::nonNull)
                .distinct()
                .toList();
        Map<String, Object> detail = new LinkedHashMap<>();
        detail.put("assignees", pendingAssignees);
        NoticeApi noticeApi = noticeApiProvider.getIfAvailable();
        if (noticeApi != null && !pendingAssignees.isEmpty()) {
            String instanceLabel = instance.getTitle() == null || instance.getTitle().isBlank()
                    ? instance.getDefKey() : instance.getTitle();
            String title = truncate("流程催办：" + instanceLabel, MAX_NOTICE_TITLE_LENGTH);
            String content = "请尽快处理流程《" + (instanceLabel == null ? "" : instanceLabel)
                    + "》节点「" + (task.getNodeName() == null ? task.getNodeKey() : task.getNodeName())
                    + "」的待办任务。";
            long noticeId = noticeApi.publish(new NoticePublishCmd(null, title, content, "USER", "USER",
                    pendingAssignees, now, null, false));
            detail.put("noticeId", noticeId);
        }
        actionRecorder.record(instance, task.getId(), URGE, task.getNodeKey(), ctx.userId(), ctx.orgId(),
                null, detail, now);
    }

    @Override
    @Transactional(propagation = org.springframework.transaction.annotation.Propagation.NOT_SUPPORTED)
    public TaskStatsDTO stats(TaskStatsQuery query) {
        TenantContext ctx = tenantCtxProvider.require();
        TaskStatsQuery q = query == null ? new TaskStatsQuery(null, null, null, null, null, null) : query;
        LambdaQueryWrapper<ProcessInstance> iw = new LambdaQueryWrapper<>();
        if (q.bizType() != null && !q.bizType().isBlank()) {
            iw.eq(ProcessInstance::getBizType, q.bizType().trim());
        }
        if (q.defKey() != null && !q.defKey().isBlank()) {
            iw.eq(ProcessInstance::getDefKey, q.defKey().trim());
        }
        if (q.source() != null && !q.source().isBlank()) {
            iw.eq(ProcessInstance::getSource, q.source().trim());
        }
        if (q.from() != null) {
            iw.ge(ProcessInstance::getStartedAt, q.from());
        }
        if (q.to() != null) {
            iw.le(ProcessInstance::getStartedAt, q.to());
        }
        if (!ctx.superAdmin()) {
            List<Long> subtree = accessChecker.currentOrgSubtree(ctx);
            if (q.orgId() != null) {
                if (!subtree.contains(q.orgId())) {
                    return emptyStats();
                }
                iw.eq(ProcessInstance::getOrgId, q.orgId());
            } else {
                iw.in(ProcessInstance::getOrgId, subtree);
            }
        } else if (q.orgId() != null) {
            iw.eq(ProcessInstance::getOrgId, q.orgId());
        }
        List<ProcessInstance> instances = instanceMapper.selectList(iw);
        Instant now = Instant.now();
        long approved = 0;
        long rejected = 0;
        long withdrawn = 0;
        long terminated = 0;
        Map<String, long[]> byDefCounts = new LinkedHashMap<>();
        Map<String, List<Double>> byDefDurations = new LinkedHashMap<>();
        List<Double> durations = new ArrayList<>();
        for (ProcessInstance instance : instances) {
            long[] counts = byDefCounts.computeIfAbsent(instance.getDefKey(), k -> new long[3]);
            counts[0]++;
            switch (instance.getStatus()) {
                case COMPLETED -> {
                    approved++;
                    counts[1]++;
                }
                case TERMINATED -> {
                    if ("REJECTED".equals(instance.getResult())) {
                        rejected++;
                    } else {
                        terminated++;
                    }
                }
                case "WITHDRAWN" -> withdrawn++;
                default -> {
                }
            }
            if (instance.getEndedAt() != null && instance.getStartedAt() != null) {
                double seconds = Duration.between(instance.getStartedAt(), instance.getEndedAt()).getSeconds();
                durations.add(seconds);
                byDefDurations.computeIfAbsent(instance.getDefKey(), k -> new ArrayList<>()).add(seconds);
            }
        }
        LambdaQueryWrapper<ProcessTask> tw = new LambdaQueryWrapper<ProcessTask>()
                .eq(ProcessTask::getStatus, PENDING);
        if (!instances.isEmpty()) {
            tw.in(ProcessTask::getInstanceId, instances.stream().map(ProcessInstance::getId).toList());
        } else {
            tw.eq(ProcessTask::getInstanceId, -1L);
        }
        List<ProcessTask> pendingTasks = taskMapper.selectList(tw);
        long overdue = pendingTasks.stream()
                .filter(t -> t.getDueAt() != null && t.getDueAt().isBefore(now)).count();
        Map<Long, ProcessInstance> instanceById = new HashMap<>();
        for (ProcessInstance instance : instances) {
            instanceById.put(instance.getId(), instance);
        }
        Map<String, Long> overdueByDef = new HashMap<>();
        Map<String, Long> pendingByDef = new HashMap<>();
        for (ProcessTask task : pendingTasks) {
            ProcessInstance instance = instanceById.get(task.getInstanceId());
            if (instance == null) {
                continue;
            }
            pendingByDef.merge(instance.getDefKey(), 1L, Long::sum);
            if (task.getDueAt() != null && task.getDueAt().isBefore(now)) {
                overdueByDef.merge(instance.getDefKey(), 1L, Long::sum);
            }
        }
        Map<String, String> defNames = new HashMap<>();
        for (ProcessDefinition definition : definitionMapper.selectList(
                new LambdaQueryWrapper<ProcessDefinition>().orderByAsc(ProcessDefinition::getDefVersion))) {
            defNames.put(definition.getDefKey(), definition.getName());
        }
        List<DefStatDTO> byDefinition = new ArrayList<>();
        for (Map.Entry<String, long[]> entry : byDefCounts.entrySet()) {
            String defKey = entry.getKey();
            long[] counts = entry.getValue();
            List<Double> defDurations = byDefDurations.getOrDefault(defKey, List.of());
            byDefinition.add(new DefStatDTO(defKey, defNames.get(defKey), counts[0], counts[1],
                    pendingByDef.getOrDefault(defKey, 0L), overdueByDef.getOrDefault(defKey, 0L),
                    average(defDurations)));
        }
        return new TaskStatsDTO(instances.size(), approved, rejected, withdrawn, terminated,
                pendingTasks.size(), overdue, average(durations), p95(durations), byDefinition);
    }

    private static TaskStatsDTO emptyStats() {
        return new TaskStatsDTO(0, 0, 0, 0, 0, 0, 0, null, null, List.of());
    }

    private static Double average(List<Double> values) {
        if (values == null || values.isEmpty()) {
            return null;
        }
        return values.stream().mapToDouble(Double::doubleValue).average().orElse(0);
    }

    private static Double p95(List<Double> values) {
        if (values == null || values.isEmpty()) {
            return null;
        }
        List<Double> sorted = values.stream().sorted(Comparator.naturalOrder()).toList();
        int index = (int) Math.ceil(sorted.size() * 0.95) - 1;
        return sorted.get(Math.max(0, Math.min(sorted.size() - 1, index)));
    }

    private PageResult<TaskDTO> queryTasks(TaskQuery query, boolean pending) {
        TenantContext ctx = tenantCtxProvider.require();
        TaskQuery q = query == null
                ? new TaskQuery(null, null, null, null, null, null, null, null, null, null, 1, 10) : query;
        int pageNum = q.pageNum() <= 0 ? 1 : q.pageNum();
        int pageSize = q.pageSize() <= 0 ? 10 : Math.min(q.pageSize(), MAX_PAGE_SIZE);
        boolean allPermitted = accessChecker.hasTaskAllAuthority();
        boolean viewingAll = allPermitted && q.assigneeId() == null;
        Long assigneeId = viewingAll ? null : (allPermitted && q.assigneeId() != null ? q.assigneeId() : ctx.userId());
        boolean hasInstanceFilter = (q.bizType() != null && !q.bizType().isBlank())
                || (q.defKey() != null && !q.defKey().isBlank())
                || (q.keyword() != null && !q.keyword().isBlank())
                || (q.source() != null && !q.source().isBlank())
                || q.orgId() != null
                || (viewingAll && !ctx.superAdmin());
        List<Long> instanceIds = null;
        if (hasInstanceFilter) {
            LambdaQueryWrapper<ProcessInstance> iw = new LambdaQueryWrapper<>();
            if (q.bizType() != null && !q.bizType().isBlank()) {
                iw.eq(ProcessInstance::getBizType, q.bizType().trim());
            }
            if (q.defKey() != null && !q.defKey().isBlank()) {
                iw.eq(ProcessInstance::getDefKey, q.defKey().trim());
            }
            if (q.keyword() != null && !q.keyword().isBlank()) {
                iw.like(ProcessInstance::getTitle, q.keyword().trim());
            }
            if (q.source() != null && !q.source().isBlank()) {
                iw.eq(ProcessInstance::getSource, q.source().trim());
            }
            if (q.orgId() != null) {
                iw.eq(ProcessInstance::getOrgId, q.orgId());
            }
            if (viewingAll && !ctx.superAdmin()) {
                List<Long> subtree = accessChecker.currentOrgSubtree(ctx);
                if (subtree.isEmpty()) {
                    return PageResult.empty(pageNum, pageSize);
                }
                if (q.orgId() != null) {
                    if (!subtree.contains(q.orgId())) {
                        return PageResult.empty(pageNum, pageSize);
                    }
                } else {
                    iw.in(ProcessInstance::getOrgId, subtree);
                }
            }
            List<Object> ids = instanceMapper.selectObjs(iw.select(ProcessInstance::getId));
            instanceIds = new ArrayList<>(ids.size());
            for (Object value : ids) {
                if (value instanceof Number number) {
                    instanceIds.add(number.longValue());
                }
            }
            if (instanceIds.isEmpty()) {
                return PageResult.empty(pageNum, pageSize);
            }
        }
        LambdaQueryWrapper<ProcessTask> wrapper = new LambdaQueryWrapper<>();
        if (pending) {
            wrapper.eq(ProcessTask::getStatus, PENDING);
        } else {
            wrapper.eq(ProcessTask::getStatus, TASK_COMPLETED).in(ProcessTask::getAction, APPROVE, REJECT);
        }
        if (assigneeId != null) {
            wrapper.eq(ProcessTask::getAssigneeId, assigneeId);
        }
        if (q.createdFrom() != null) {
            wrapper.ge(ProcessTask::getCreatedAt, q.createdFrom());
        }
        if (q.createdTo() != null) {
            wrapper.le(ProcessTask::getCreatedAt, q.createdTo());
        }
        if (Boolean.TRUE.equals(q.overdueOnly())) {
            wrapper.isNotNull(ProcessTask::getDueAt).lt(ProcessTask::getDueAt, Instant.now());
        }
        if (instanceIds != null) {
            wrapper.in(ProcessTask::getInstanceId, instanceIds);
        }
        if (pending) {
            wrapper.orderByDesc(ProcessTask::getCreatedAt).orderByDesc(ProcessTask::getId);
        } else {
            wrapper.orderByDesc(ProcessTask::getCompletedAt).orderByDesc(ProcessTask::getId);
        }
        Page<ProcessTask> page = taskMapper.selectPage(new Page<>(pageNum, pageSize), wrapper);
        Map<Long, ProcessInstance> instances = loadInstances(page.getRecords());
        List<TaskDTO> records = new ArrayList<>(page.getRecords().size());
        for (ProcessTask task : page.getRecords()) {
            records.add(toDto(task, instances.get(task.getInstanceId())));
        }
        return PageResult.from(pageNum, pageSize, page.getTotal(), records);
    }

    private Map<Long, ProcessInstance> loadInstances(List<ProcessTask> tasks) {
        Set<Long> ids = new LinkedHashSet<>();
        for (ProcessTask task : tasks) {
            ids.add(task.getInstanceId());
        }
        Map<Long, ProcessInstance> map = new HashMap<>();
        if (ids.isEmpty()) {
            return map;
        }
        for (ProcessInstance instance : instanceMapper.selectBatchIds(ids)) {
            map.put(instance.getId(), instance);
        }
        return map;
    }

    private TaskDTO toDto(ProcessTask task, ProcessInstance instance) {
        return new TaskDTO(
                task.getId(),
                task.getInstanceId(),
                task.getNodeKey(),
                task.getNodeName(),
                task.getAssigneeId(),
                task.getAssigneeOrgId(),
                task.getStatus(),
                task.getAction(),
                task.getDueAt(),
                task.getCompletedAt(),
                task.getVersion(),
                instance == null ? null : instance.getDefKey(),
                instance == null ? null : instance.getDefVersion(),
                instance == null ? null : instance.getBizType(),
                instance == null ? null : instance.getBizId(),
                instance == null ? null : instance.getTitle(),
                instance == null || instance.getSummary() == null ? null : JsonUtils.toMap(instance.getSummary()),
                instance == null ? null : instance.getBizUrl(),
                instance == null ? null : instance.getSource(),
                instance == null ? null : instance.getInitiatorId(),
                instance == null ? null : instance.getOrgId(),
                instance == null ? null : instance.getStartedAt());
    }

    private ProcessTask requireTask(long taskId) {
        ProcessTask task = taskMapper.selectById(taskId);
        if (task == null) {
            throw new BusinessException(WorkflowErrorCode.WF_TASK_NOT_FOUND, "任务不存在: " + taskId);
        }
        return task;
    }

    private ProcessInstance lockInstance(long instanceId) {
        Long locked = instanceMapper.lockById(instanceId);
        if (locked == null) {
            throw new BusinessException(WorkflowErrorCode.WF_INSTANCE_NOT_FOUND, "流程实例不存在: " + instanceId);
        }
        ProcessInstance instance = instanceMapper.selectById(instanceId);
        if (instance == null) {
            throw new BusinessException(WorkflowErrorCode.WF_INSTANCE_NOT_FOUND, "流程实例不存在: " + instanceId);
        }
        return instance;
    }

    private void lockTask(long taskId) {
        taskMapper.lockById(taskId);
    }

    private ProcessNode findNode(ProcessInstance instance, String nodeKey) {
        return nodeMapper.selectOne(new LambdaQueryWrapper<ProcessNode>()
                .eq(ProcessNode::getDefinitionId, instance.getDefinitionId())
                .eq(ProcessNode::getNodeKey, nodeKey)
                .last("LIMIT 1"));
    }

    private List<ProcessTask> pendingNodeTasks(long instanceId, String flowableTaskId, long excludeTaskId) {
        return taskMapper.selectList(new LambdaQueryWrapper<ProcessTask>()
                .eq(ProcessTask::getInstanceId, instanceId)
                .eq(ProcessTask::getFlowableTaskId, flowableTaskId)
                .eq(ProcessTask::getStatus, PENDING)
                .ne(ProcessTask::getId, excludeTaskId));
    }

    private void ensureTargetNotPending(long instanceId, String nodeKey, Long excludeTaskId, Long targetUserId,
            WorkflowErrorCode errorCode, String message) {
        LambdaQueryWrapper<ProcessTask> wrapper = new LambdaQueryWrapper<ProcessTask>()
                .eq(ProcessTask::getInstanceId, instanceId)
                .eq(ProcessTask::getNodeKey, nodeKey)
                .eq(ProcessTask::getStatus, PENDING)
                .eq(ProcessTask::getAssigneeId, targetUserId);
        if (excludeTaskId != null) {
            wrapper.ne(ProcessTask::getId, excludeTaskId);
        }
        List<ProcessTask> existing = taskMapper.selectList(wrapper);
        if (existing != null && !existing.isEmpty()) {
            throw new BusinessException(errorCode, message);
        }
    }

    private ProcessEngine requireEngine() {
        ProcessEngine engine = processEngineProvider.getIfAvailable();
        if (engine == null) {
            throw new BusinessException(WorkflowErrorCode.WF_FLOWABLE_ERROR, "流程引擎未就绪");
        }
        return engine;
    }

    private void requirePendingAndAssignee(ProcessTask task, Integer version, TenantContext ctx) {
        if (!PENDING.equals(task.getStatus())) {
            throw new BusinessException(WorkflowErrorCode.WF_TASK_STATE_CONFLICT, "任务已处理: " + task.getStatus());
        }
        if (!Long.valueOf(ctx.userId()).equals(task.getAssigneeId())) {
            throw new BusinessException(WorkflowErrorCode.WF_TASK_NOT_ASSIGNEE, "非当前办理人");
        }
        if (version != null && !version.equals(task.getVersion())) {
            throw new BusinessException(WorkflowErrorCode.WF_TASK_STATE_CONFLICT, "任务版本冲突");
        }
    }

    private void requirePendingAndAssigneeOrAdmin(ProcessTask task, Integer version, TenantContext ctx) {
        if (!PENDING.equals(task.getStatus())) {
            throw new BusinessException(WorkflowErrorCode.WF_TASK_STATE_CONFLICT, "任务已处理: " + task.getStatus());
        }
        boolean assignee = Long.valueOf(ctx.userId()).equals(task.getAssigneeId());
        if (!assignee && !ctx.superAdmin() && !accessChecker.hasTaskAllAuthority()) {
            throw new BusinessException(WorkflowErrorCode.WF_TASK_NOT_ASSIGNEE, "非当前办理人");
        }
        if (version != null && !version.equals(task.getVersion())) {
            throw new BusinessException(WorkflowErrorCode.WF_TASK_STATE_CONFLICT, "任务版本冲突");
        }
    }

    private void requireAssignableTarget(ProcessInstance instance, String nodeKey, Long userId, String label) {
        UserApi userApi = userApiProvider.getIfAvailable();
        if (userApi != null) {
            var user = userApi.get(userId).orElse(null);
            if (user == null || !"ACTIVE".equals(user.status())) {
                throw new BusinessException(WorkflowErrorCode.WF_TRANSFER_TARGET_INVALID,
                        label + "目标用户不存在或已停用: " + userId);
            }
        }
        ProcessNode node = findNode(instance, nodeKey);
        if (node == null || node.getSodPermissionCode() == null || node.getSodPermissionCode().isBlank()) {
            return;
        }
        SoDCheckApi sodCheckApi = sodCheckApiProvider.getIfAvailable();
        if (sodCheckApi == null) {
            return;
        }
        var result = sodCheckApi.check(userId, List.of(node.getSodPermissionCode().trim()));
        if (result == null || !result.passed()) {
            throw new BusinessException(WorkflowErrorCode.WF_SOD_CONFLICT,
                    label + "目标用户命中 SoD 冲突: " + userId);
        }
    }

    private void finishTask(ProcessTask task, String action, Long operatorId, Instant now) {
        task.setStatus(TASK_COMPLETED);
        task.setAction(action);
        task.setCompletedAt(now);
        task.setUpdatedAt(now);
        task.setUpdatedBy(operatorId);
        int updated = taskMapper.updateById(task);
        if (updated == 0) {
            throw new BusinessException(WorkflowErrorCode.WF_TASK_STATE_CONFLICT, "任务状态冲突");
        }
    }

    private void cancelSiblingTasks(long instanceId, String flowableTaskId, Long excludeTaskId,
            Long operatorId, Instant now) {
        LambdaQueryWrapper<ProcessTask> wrapper = new LambdaQueryWrapper<ProcessTask>()
                .eq(ProcessTask::getInstanceId, instanceId)
                .eq(ProcessTask::getStatus, PENDING)
                .ne(ProcessTask::getId, excludeTaskId);
        if (flowableTaskId != null) {
            wrapper.eq(ProcessTask::getFlowableTaskId, flowableTaskId);
        }
        for (ProcessTask sibling : taskMapper.selectList(wrapper)) {
            sibling.setStatus(TASK_CANCELLED);
            sibling.setAction("CANCEL");
            sibling.setCompletedAt(now);
            sibling.setUpdatedAt(now);
            sibling.setUpdatedBy(operatorId);
            taskMapper.updateById(sibling);
        }
    }

    private Map<String, Object> buildVariables(Map<String, Object> variables, Map<String, Object> formData) {
        Map<String, Object> merged = new LinkedHashMap<>();
        if (variables != null) {
            for (Map.Entry<String, Object> entry : variables.entrySet()) {
                if (entry.getKey() == null || entry.getKey().isBlank()) {
                    throw new BusinessException(WorkflowErrorCode.WF_VARIABLE_INVALID, "流程变量名不能为空");
                }
                if (entry.getValue() instanceof Map<?, ?>) {
                    throw new BusinessException(WorkflowErrorCode.WF_VARIABLE_INVALID,
                            "流程变量值不支持对象: " + entry.getKey());
                }
            }
            merged.putAll(variables);
        }
        if (formData != null) {
            for (Map.Entry<String, Object> entry : formData.entrySet()) {
                if (entry.getKey() != null && !entry.getKey().isBlank()
                        && !(entry.getValue() instanceof Map<?, ?>)) {
                    merged.put(entry.getKey(), entry.getValue());
                }
            }
        }
        return merged;
    }

    private static Map<String, Object> actionDetail(TaskCompleteCmd cmd) {
        Map<String, Object> detail = new LinkedHashMap<>();
        if (cmd.attachmentIds() != null && !cmd.attachmentIds().isEmpty()) {
            detail.put("attachmentIds", cmd.attachmentIds());
        }
        if (cmd.formData() != null && !cmd.formData().isEmpty()) {
            detail.put("formData", cmd.formData());
        }
        if (cmd.variables() != null && !cmd.variables().isEmpty()) {
            detail.put("addedVariables", cmd.variables());
        }
        return detail;
    }

    private static String truncate(String value, int max) {
        if (value == null || value.length() <= max) {
            return value;
        }
        return value.substring(0, max);
    }
}
