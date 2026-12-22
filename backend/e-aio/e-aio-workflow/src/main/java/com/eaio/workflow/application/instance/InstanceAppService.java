package com.eaio.workflow.application.instance;

import java.time.Instant;
import java.util.ArrayList;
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
import com.eaio.common.exception.JsonException;
import com.eaio.common.id.IdGenerator;
import com.eaio.common.json.JsonUtils;
import com.eaio.iam.api.TenantCtxProvider;
import com.eaio.iam.api.dto.TenantContext;
import com.eaio.workflow.api.ProcessApi;
import com.eaio.workflow.api.WorkflowErrorCode;
import com.eaio.workflow.api.dto.ProcessActionDTO;
import com.eaio.workflow.api.dto.ProcessDefinitionDTO;
import com.eaio.workflow.api.dto.ProcessInstanceDTO;
import com.eaio.workflow.api.dto.ProcessInstanceQuery;
import com.eaio.workflow.api.dto.ProcessSource;
import com.eaio.workflow.api.dto.ProcessStartCmd;
import com.eaio.workflow.application.form.FormDataService;
import com.eaio.workflow.domain.definition.ProcessDefinition;
import com.eaio.workflow.domain.instance.ProcessAction;
import com.eaio.workflow.domain.instance.ProcessInstance;
import com.eaio.workflow.domain.instance.ProcessTask;
import com.eaio.workflow.infrastructure.persistence.mapper.ProcessActionMapper;
import com.eaio.workflow.infrastructure.persistence.mapper.ProcessDefinitionMapper;
import com.eaio.workflow.infrastructure.persistence.mapper.ProcessInstanceMapper;
import com.eaio.workflow.infrastructure.persistence.mapper.ProcessTaskMapper;
import org.flowable.common.engine.api.FlowableException;
import org.flowable.engine.ProcessEngine;
import org.flowable.engine.repository.ProcessDefinitionQuery;
import org.springframework.beans.factory.ObjectProvider;
import org.springframework.boot.autoconfigure.condition.ConditionalOnProperty;
import org.springframework.dao.DuplicateKeyException;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

@Service
@ConditionalOnProperty(name = "spring.datasource.url")
public class InstanceAppService implements ProcessApi {

    private static final String RUNNING = "RUNNING";
    private static final String SUSPENDED = "SUSPENDED";
    private static final String COMPLETED = "COMPLETED";
    private static final String TERMINATED = "TERMINATED";
    private static final String WITHDRAWN = "WITHDRAWN";
    private static final String PENDING = "PENDING";
    private static final String TASK_COMPLETED = "COMPLETED";
    private static final String TASK_CANCELLED = "CANCELLED";
    private static final int MAX_TITLE_LENGTH = 200;
    private static final int MAX_BIZ_ID_LENGTH = 64;
    private static final int MAX_BIZ_URL_LENGTH = 512;

    private final ProcessDefinitionMapper definitionMapper;
    private final ProcessInstanceMapper instanceMapper;
    private final ProcessTaskMapper taskMapper;
    private final ProcessActionMapper actionMapper;
    private final IdGenerator idGenerator;
    private final TenantCtxProvider tenantCtxProvider;
    private final ObjectProvider<ProcessEngine> processEngineProvider;
    private final WorkflowAccessChecker accessChecker;
    private final NodeTaskRunner nodeTaskRunner;
    private final CrossOrgGrantManager crossOrgGrantManager;
    private final WorkflowActionRecorder actionRecorder;
    private final FormDataService formDataService;

    public InstanceAppService(ProcessDefinitionMapper definitionMapper, ProcessInstanceMapper instanceMapper,
            ProcessTaskMapper taskMapper, ProcessActionMapper actionMapper, IdGenerator idGenerator,
            TenantCtxProvider tenantCtxProvider, ObjectProvider<ProcessEngine> processEngineProvider,
            WorkflowAccessChecker accessChecker, NodeTaskRunner nodeTaskRunner,
            CrossOrgGrantManager crossOrgGrantManager, WorkflowActionRecorder actionRecorder,
            FormDataService formDataService) {
        this.definitionMapper = definitionMapper;
        this.instanceMapper = instanceMapper;
        this.taskMapper = taskMapper;
        this.actionMapper = actionMapper;
        this.idGenerator = idGenerator;
        this.tenantCtxProvider = tenantCtxProvider;
        this.processEngineProvider = processEngineProvider;
        this.accessChecker = accessChecker;
        this.nodeTaskRunner = nodeTaskRunner;
        this.crossOrgGrantManager = crossOrgGrantManager;
        this.actionRecorder = actionRecorder;
        this.formDataService = formDataService;
    }

    @Override
    @Transactional(rollbackFor = Exception.class)
    @AuditLog(module = "workflow", action = AuditAction.SUBMIT, objectType = "workflow_instance",
            objectId = "#cmd.defKey()", objectIdAfter = "#result", summary = "'发起流程 ' + #cmd.title()")
    public long start(ProcessStartCmd cmd) {
        TenantContext ctx = tenantCtxProvider.require();
        validateStartCmd(cmd);
        String defKey = cmd.defKey().trim();
        ProcessDefinition definition = resolvePublishedDefinition(defKey, cmd.defVersion());
        if (cmd.formData() == null && formDataService.hasBinding(definition.getId(), "START")) {
            throw new BusinessException(WorkflowErrorCode.WF_FORM_DATA_INVALID,
                    "START 节点已绑定表单，formData 不能为空");
        }
        Long activeCount = instanceMapper.selectCount(new LambdaQueryWrapper<ProcessInstance>()
                .eq(ProcessInstance::getBizType, cmd.bizType().trim())
                .eq(ProcessInstance::getBizId, cmd.bizId().trim())
                .in(ProcessInstance::getStatus, RUNNING, SUSPENDED));
        if (activeCount != null && activeCount > 0) {
            throw new BusinessException(WorkflowErrorCode.WF_INSTANCE_ACTIVE_DUPLICATED,
                    "同一单据已有活动实例: " + cmd.bizType() + "/" + cmd.bizId());
        }
        ProcessSource source = cmd.source() == null ? ProcessSource.DIRECT : cmd.source();
        long instanceId = idGenerator.nextId();
        Instant now = Instant.now();
        Map<String, Object> variables = buildVariables(cmd, instanceId, ctx);
        FormDataService.FormSubmission formSubmission = formDataService.prepare(definition.getId(), "START",
                cmd.formData(), variables);
        if (formSubmission != null) {
            formDataService.mergeVariables(variables, formSubmission);
        } else if (cmd.formData() != null) {
            variables.putAll(flattenFormData(cmd.formData()));
        }
        GatewayRouter.RouteResult route = GatewayRouter.routeFromStart(definition, variables);
        variables.putAll(route.variables());
        String flowableInstanceId = startFlowable(definition, instanceId, variables, source);
        ProcessInstance instance = new ProcessInstance();
        instance.setId(instanceId);
        instance.setDefinitionId(definition.getId());
        instance.setDefKey(definition.getDefKey());
        instance.setDefVersion(definition.getDefVersion());
        instance.setFlowableInstanceId(flowableInstanceId);
        instance.setBizType(cmd.bizType().trim());
        instance.setBizId(cmd.bizId().trim());
        instance.setTitle(cmd.title().trim());
        instance.setSummary(cmd.summary() == null ? null : JsonUtils.toJson(cmd.summary()));
        instance.setBizUrl(cmd.bizUrl() == null || cmd.bizUrl().isBlank() ? null : cmd.bizUrl().trim());
        instance.setSource(source.name());
        instance.setInitiatorId(ctx.userId());
        instance.setOrgId(ctx.orgId());
        instance.setStatus(RUNNING);
        instance.setStartedAt(now);
        instance.setCreatedAt(now);
        instance.setCreatedBy(ctx.userId());
        instance.setUpdatedAt(now);
        instance.setUpdatedBy(ctx.userId());
        instance.setVersion(0);
        instance.setDeleted(false);
        try {
            instanceMapper.insert(instance);
        } catch (DuplicateKeyException ex) {
            throw new BusinessException(WorkflowErrorCode.WF_INSTANCE_ACTIVE_DUPLICATED,
                    "同一单据已有活动实例: " + cmd.bizType() + "/" + cmd.bizId());
        }
        if (formSubmission != null) {
            formDataService.save(instanceId, "START", formSubmission, ctx.userId(), now);
        }
        NodeTaskRunner.TaskCreationResult taskBatch = nodeTaskRunner.createActiveTasks(instance, definition,
                ctx.userId());
        List<ProcessTask> tasks = taskBatch.tasks();
        Map<String, Object> startDetail = new LinkedHashMap<>();
        startDetail.put("defKey", definition.getDefKey());
        startDetail.put("defVersion", definition.getDefVersion());
        startDetail.put("route", route.decisions());
        if (!taskBatch.assignments().isEmpty()) {
            startDetail.put("assignments", taskBatch.assignments());
        }
        if (tasks.isEmpty()) {
            instance.setStatus(COMPLETED);
            instance.setResult("APPROVED");
            instance.setEndedAt(now);
            instance.setUpdatedAt(now);
            instanceMapper.updateById(instance);
            actionRecorder.record(instance, null, "START", null, ctx.userId(), ctx.orgId(), null,
                    startDetail, now);
            actionRecorder.record(instance, null, "COMPLETE", null, ctx.userId(), ctx.orgId(), null,
                    null, now);
            actionRecorder.emitCompleted(instance, ctx.userId(), null, now);
        } else {
            ProcessTask first = tasks.get(0);
            instance.setCurrentNodeKey(first.getNodeKey());
            instance.setCurrentNodeName(first.getNodeName());
            instanceMapper.updateById(instance);
            actionRecorder.record(instance, null, "START", first.getNodeKey(), ctx.userId(), ctx.orgId(),
                    null, startDetail, now);
        }
        return instanceId;
    }

    @Override
    @Transactional(readOnly = true)
    public ProcessDefinitionDTO getLatestPublishedDefinition(String defKey) {
        if (defKey == null || defKey.isBlank()) {
            throw new BusinessException(WorkflowErrorCode.WF_DEFINITION_NOT_FOUND, "流程定义不存在: " + defKey);
        }
        ProcessDefinition definition = resolvePublishedDefinition(defKey.trim(), null);
        Map<String, Object> schema;
        try {
            schema = definition.getVariableSchema() == null || definition.getVariableSchema().isBlank()
                    ? Map.of() : JsonUtils.toMap(definition.getVariableSchema());
        } catch (JsonException ex) {
            schema = Map.of();
        }
        if (schema == null) {
            schema = Map.of();
        }
        return new ProcessDefinitionDTO(definition.getId(), definition.getDefKey(), definition.getName(),
                definition.getCategory(), definition.getDefVersion(), definition.getStatus(),
                definition.getFlowableDefId(), null, schema, definition.getBizResourceCode(),
                definition.getDescription(), definition.getPublishedAt(), definition.getPublishedBy(),
                definition.getVersion(), definition.getCreatedAt(), definition.getUpdatedAt());
    }

    @Override
    @Transactional(readOnly = true)
    public ProcessInstanceDTO get(long instanceId) {
        TenantContext ctx = tenantCtxProvider.require();
        ProcessInstance instance = requireInstance(instanceId);
        accessChecker.requireInstanceVisible(instance, ctx, accessChecker.hasInstanceAllAuthority());
        return toDto(instance);
    }

    @Override
    @Transactional(readOnly = true)
    public PageResult<ProcessInstanceDTO> getPage(ProcessInstanceQuery query) {
        TenantContext ctx = tenantCtxProvider.require();
        ProcessInstanceQuery q = query == null
                ? new ProcessInstanceQuery(null, null, null, null, null, null, null, null, null, null, 1, 10)
                : query;
        int pageNum = q.pageNum() <= 0 ? 1 : q.pageNum();
        int pageSize = q.pageSize() <= 0 ? 10 : Math.min(q.pageSize(), 200);
        boolean allPermitted = ctx.superAdmin() || accessChecker.hasInstanceAllAuthority();
        LambdaQueryWrapper<ProcessInstance> wrapper = new LambdaQueryWrapper<>();
        if (q.bizType() != null && !q.bizType().isBlank()) {
            wrapper.eq(ProcessInstance::getBizType, q.bizType().trim());
        }
        if (q.bizId() != null && !q.bizId().isBlank()) {
            wrapper.eq(ProcessInstance::getBizId, q.bizId().trim());
        }
        if (q.defKey() != null && !q.defKey().isBlank()) {
            wrapper.eq(ProcessInstance::getDefKey, q.defKey().trim());
        }
        if (q.status() != null && !q.status().isBlank()) {
            wrapper.eq(ProcessInstance::getStatus, q.status().trim());
        }
        if (q.source() != null && !q.source().isBlank()) {
            wrapper.eq(ProcessInstance::getSource, q.source().trim());
        }
        if (q.initiatorId() != null) {
            wrapper.eq(ProcessInstance::getInitiatorId, q.initiatorId());
        }
        if (q.keyword() != null && !q.keyword().isBlank()) {
            wrapper.like(ProcessInstance::getTitle, q.keyword().trim());
        }
        if (q.startedFrom() != null) {
            wrapper.ge(ProcessInstance::getStartedAt, q.startedFrom());
        }
        if (q.startedTo() != null) {
            wrapper.le(ProcessInstance::getStartedAt, q.startedTo());
        }
        if (!ctx.superAdmin()) {
            List<Long> subtree = accessChecker.currentOrgSubtree(ctx);
            if (subtree.isEmpty()) {
                return PageResult.empty(pageNum, pageSize);
            }
            if (q.orgId() != null) {
                if (!subtree.contains(q.orgId())) {
                    return PageResult.empty(pageNum, pageSize);
                }
                wrapper.eq(ProcessInstance::getOrgId, q.orgId());
            } else {
                wrapper.in(ProcessInstance::getOrgId, subtree);
            }
        } else if (q.orgId() != null) {
            wrapper.eq(ProcessInstance::getOrgId, q.orgId());
        }
        if (!allPermitted) {
            Long userId = ctx.userId();
            Set<Long> related = relatedInstanceIds(userId);
            wrapper.and(w -> {
                w.eq(ProcessInstance::getInitiatorId, userId);
                if (!related.isEmpty()) {
                    w.or().in(ProcessInstance::getId, related);
                }
            });
        }
        wrapper.orderByDesc(ProcessInstance::getStartedAt).orderByDesc(ProcessInstance::getId);
        Page<ProcessInstance> page = instanceMapper.selectPage(new Page<>(pageNum, pageSize), wrapper);
        List<ProcessInstanceDTO> records = page.getRecords().stream().map(this::toDto).toList();
        return PageResult.from(pageNum, pageSize, page.getTotal(), records);
    }

    @Override
    @Transactional(rollbackFor = Exception.class)
    @AuditLog(module = "workflow", action = AuditAction.UPDATE, objectType = "workflow_instance",
            objectId = "#instanceId", summary = "'挂起流程实例 ' + #instanceId")
    public void suspend(long instanceId, String reason) {
        TenantContext ctx = tenantCtxProvider.require();
        ProcessInstance instance = lockInstance(instanceId);
        requireLifecyclePermission(instance, ctx, "workflow:instance:suspend", "挂起");
        if (!RUNNING.equals(instance.getStatus())) {
            throw new BusinessException(WorkflowErrorCode.WF_INSTANCE_STATE_INVALID,
                    "仅运行中的实例可以挂起: " + instance.getStatus());
        }
        ProcessEngine engine = requireEngine();
        try {
            engine.getRuntimeService().suspendProcessInstanceById(instance.getFlowableInstanceId());
        } catch (FlowableException ex) {
            throw new BusinessException(WorkflowErrorCode.WF_FLOWABLE_ERROR, ex);
        }
        Instant now = Instant.now();
        instance.setStatus(SUSPENDED);
        instance.setUpdatedAt(now);
        instance.setUpdatedBy(ctx.userId());
        instanceMapper.updateById(instance);
        actionRecorder.record(instance, null, "SUSPEND", instance.getCurrentNodeKey(), ctx.userId(),
                ctx.orgId(), reason, null, now);
    }

    @Override
    @Transactional(rollbackFor = Exception.class)
    @AuditLog(module = "workflow", action = AuditAction.UPDATE, objectType = "workflow_instance",
            objectId = "#instanceId", summary = "'恢复流程实例 ' + #instanceId")
    public void resume(long instanceId) {
        TenantContext ctx = tenantCtxProvider.require();
        ProcessInstance instance = lockInstance(instanceId);
        requireLifecyclePermission(instance, ctx, "workflow:instance:resume", "恢复");
        if (!SUSPENDED.equals(instance.getStatus())) {
            throw new BusinessException(WorkflowErrorCode.WF_INSTANCE_STATE_INVALID,
                    "仅挂起中的实例可以恢复: " + instance.getStatus());
        }
        ProcessEngine engine = requireEngine();
        try {
            engine.getRuntimeService().activateProcessInstanceById(instance.getFlowableInstanceId());
        } catch (FlowableException ex) {
            throw new BusinessException(WorkflowErrorCode.WF_FLOWABLE_ERROR, ex);
        }
        Instant now = Instant.now();
        instance.setStatus(RUNNING);
        instance.setUpdatedAt(now);
        instance.setUpdatedBy(ctx.userId());
        instanceMapper.updateById(instance);
        actionRecorder.record(instance, null, "RESUME", instance.getCurrentNodeKey(), ctx.userId(),
                ctx.orgId(), null, null, now);
    }

    @Override
    @Transactional(rollbackFor = Exception.class)
    @AuditLog(module = "workflow", action = AuditAction.UPDATE, objectType = "workflow_instance",
            objectId = "#instanceId", summary = "'终止流程实例 ' + #instanceId")
    public void terminate(long instanceId, String reason) {
        TenantContext ctx = tenantCtxProvider.require();
        ProcessInstance instance = lockInstance(instanceId);
        if (!RUNNING.equals(instance.getStatus()) && !SUSPENDED.equals(instance.getStatus())) {
            throw new BusinessException(WorkflowErrorCode.WF_INSTANCE_STATE_INVALID,
                    "仅活动实例可以终止: " + instance.getStatus());
        }
        Instant now = Instant.now();
        cancelPendingTasks(instance.getId(), null, ctx.userId(), now);
        deleteFlowableInstance(instance, SUSPENDED.equals(instance.getStatus()), reason);
        instance.setStatus(TERMINATED);
        instance.setResult(null);
        instance.setEndedAt(now);
        instance.setUpdatedAt(now);
        instance.setUpdatedBy(ctx.userId());
        instanceMapper.updateById(instance);
        crossOrgGrantManager.revokeIfNeeded(instance, definitionMapper.selectById(instance.getDefinitionId()));
        actionRecorder.record(instance, null, "TERMINATE", instance.getCurrentNodeKey(), ctx.userId(),
                ctx.orgId(), reason, null, now);
        actionRecorder.emitCompleted(instance, ctx.userId(), reason, now);
    }

    @Override
    @Transactional(rollbackFor = Exception.class)
    @AuditLog(module = "workflow", action = AuditAction.UPDATE, objectType = "workflow_instance",
            objectId = "#instanceId", summary = "'撤回流程实例 ' + #instanceId")
    public void withdraw(long instanceId, String reason) {
        TenantContext ctx = tenantCtxProvider.require();
        ProcessInstance instance = lockInstance(instanceId);
        if (!RUNNING.equals(instance.getStatus())) {
            throw new BusinessException(WorkflowErrorCode.WF_INSTANCE_STATE_INVALID,
                    "仅运行中的实例可以撤回: " + instance.getStatus());
        }
        if (!Long.valueOf(ctx.userId()).equals(instance.getInitiatorId())) {
            throw new BusinessException(WorkflowErrorCode.WF_WITHDRAW_NOT_ALLOWED, "仅发起人可以撤回");
        }
        Long acted = taskMapper.selectCount(new LambdaQueryWrapper<ProcessTask>()
                .eq(ProcessTask::getInstanceId, instanceId)
                .eq(ProcessTask::getStatus, TASK_COMPLETED)
                .in(ProcessTask::getAction, "APPROVE", "REJECT"));
        if (acted != null && acted > 0) {
            throw new BusinessException(WorkflowErrorCode.WF_WITHDRAW_NOT_ALLOWED, "已有任务处理结果，不能撤回");
        }
        Instant now = Instant.now();
        cancelPendingTasks(instance.getId(), null, ctx.userId(), now);
        deleteFlowableInstance(instance, false, reason);
        instance.setStatus(WITHDRAWN);
        instance.setResult(null);
        instance.setEndedAt(now);
        instance.setUpdatedAt(now);
        instance.setUpdatedBy(ctx.userId());
        instanceMapper.updateById(instance);
        crossOrgGrantManager.revokeIfNeeded(instance, definitionMapper.selectById(instance.getDefinitionId()));
        actionRecorder.record(instance, null, "WITHDRAW", instance.getCurrentNodeKey(), ctx.userId(),
                ctx.orgId(), reason, null, now);
        actionRecorder.emitCompleted(instance, ctx.userId(), reason, now);
    }

    @Override
    @Transactional(readOnly = true)
    public List<ProcessActionDTO> getTimeline(long instanceId) {
        TenantContext ctx = tenantCtxProvider.require();
        ProcessInstance instance = requireInstance(instanceId);
        accessChecker.requireInstanceVisible(instance, ctx, accessChecker.hasInstanceAllAuthority());
        List<ProcessAction> rows = actionMapper.selectList(new LambdaQueryWrapper<ProcessAction>()
                .eq(ProcessAction::getInstanceId, instanceId)
                .orderByAsc(ProcessAction::getCreatedAt)
                .orderByAsc(ProcessAction::getId));
        List<ProcessActionDTO> result = new ArrayList<>(rows.size());
        for (ProcessAction row : rows) {
            result.add(new ProcessActionDTO(row.getId(), row.getAction(), row.getNodeKey(), row.getOperatorId(),
                    row.getComment(), row.getDetail() == null ? null : JsonUtils.toMap(row.getDetail()),
                    row.getCreatedAt()));
        }
        return result;
    }

    public ProcessInstanceDTO toDto(ProcessInstance instance) {
        return new ProcessInstanceDTO(instance.getId(), instance.getDefKey(), instance.getDefVersion(),
                instance.getBizType(), instance.getBizId(), instance.getTitle(),
                instance.getSummary() == null ? null : JsonUtils.toMap(instance.getSummary()),
                instance.getBizUrl(), instance.getSource(), instance.getInitiatorId(), instance.getOrgId(),
                instance.getStatus(), instance.getResult(), instance.getCurrentNodeKey(),
                instance.getCurrentNodeName(), instance.getStartedAt(), instance.getEndedAt(),
                instance.getVersion());
    }

    public void cancelPendingTasks(long instanceId, Long excludeTaskId, Long operatorId, Instant now) {
        LambdaQueryWrapper<ProcessTask> wrapper = new LambdaQueryWrapper<ProcessTask>()
                .eq(ProcessTask::getInstanceId, instanceId)
                .eq(ProcessTask::getStatus, PENDING);
        if (excludeTaskId != null) {
            wrapper.ne(ProcessTask::getId, excludeTaskId);
        }
        List<ProcessTask> pending = taskMapper.selectList(wrapper);
        for (ProcessTask task : pending) {
            task.setStatus(TASK_CANCELLED);
            task.setAction("CANCEL");
            task.setCompletedAt(now);
            task.setUpdatedAt(now);
            task.setUpdatedBy(operatorId);
            taskMapper.updateById(task);
        }
    }

    private ProcessInstance requireInstance(long instanceId) {
        ProcessInstance instance = instanceMapper.selectById(instanceId);
        if (instance == null) {
            throw new BusinessException(WorkflowErrorCode.WF_INSTANCE_NOT_FOUND, "流程实例不存在: " + instanceId);
        }
        return instance;
    }

    private ProcessInstance lockInstance(long instanceId) {
        Long locked = instanceMapper.lockById(instanceId);
        if (locked == null) {
            throw new BusinessException(WorkflowErrorCode.WF_INSTANCE_NOT_FOUND, "流程实例不存在: " + instanceId);
        }
        return requireInstance(instanceId);
    }

    private void requireLifecyclePermission(ProcessInstance instance, TenantContext ctx, String permission,
            String actionLabel) {
        if (ctx.superAdmin()
                || Long.valueOf(ctx.userId()).equals(instance.getInitiatorId())
                || accessChecker.hasAuthority(permission)) {
            return;
        }
        throw new BusinessException(ErrorCode.FORBIDDEN, "无权" + actionLabel + "该流程实例: " + instance.getId());
    }

    private ProcessDefinition resolvePublishedDefinition(String defKey, Integer defVersion) {
        LambdaQueryWrapper<ProcessDefinition> wrapper = new LambdaQueryWrapper<ProcessDefinition>()
                .eq(ProcessDefinition::getDefKey, defKey)
                .eq(ProcessDefinition::getStatus, "PUBLISHED");
        if (defVersion != null) {
            wrapper.eq(ProcessDefinition::getDefVersion, defVersion);
        }
        wrapper.orderByDesc(ProcessDefinition::getDefVersion).last("LIMIT 1");
        ProcessDefinition definition = definitionMapper.selectOne(wrapper);
        if (definition == null) {
            throw new BusinessException(WorkflowErrorCode.WF_DEFINITION_NOT_FOUND,
                    "流程定义不存在或未发布: " + defKey + (defVersion == null ? "" : " v" + defVersion));
        }
        return definition;
    }

    private ProcessEngine requireEngine() {
        ProcessEngine engine = processEngineProvider.getIfAvailable();
        if (engine == null) {
            throw new BusinessException(WorkflowErrorCode.WF_FLOWABLE_ERROR, "流程引擎未就绪");
        }
        return engine;
    }

    private String startFlowable(ProcessDefinition definition, long instanceId, Map<String, Object> variables,
            ProcessSource source) {
        ProcessEngine engine = requireEngine();
        try {
            ProcessDefinitionQuery definitionQuery = engine.getRepositoryService().createProcessDefinitionQuery()
                    .deploymentId(definition.getFlowableDefId())
                    .processDefinitionKey(definition.getDefKey());
            org.flowable.engine.repository.ProcessDefinition flowableDefinition = definitionQuery.singleResult();
            if (flowableDefinition == null) {
                flowableDefinition = engine.getRepositoryService().createProcessDefinitionQuery()
                        .processDefinitionKey(definition.getDefKey())
                        .latestVersion()
                        .singleResult();
            }
            if (flowableDefinition == null) {
                throw new BusinessException(WorkflowErrorCode.WF_FLOWABLE_ERROR,
                        "流程定义未部署到引擎: " + definition.getDefKey());
            }
            org.flowable.engine.runtime.ProcessInstance processInstance = engine.getRuntimeService()
                    .startProcessInstanceById(flowableDefinition.getId(), String.valueOf(instanceId), variables);
            return processInstance.getId();
        } catch (FlowableException ex) {
            throw new BusinessException(WorkflowErrorCode.WF_FLOWABLE_ERROR, ex);
        }
    }

    private void deleteFlowableInstance(ProcessInstance instance, boolean suspended, String reason) {
        ProcessEngine engine = requireEngine();
        String deleteReason = reason == null || reason.isBlank() ? "terminated" : reason;
        try {
            if (suspended) {
                engine.getRuntimeService().activateProcessInstanceById(instance.getFlowableInstanceId());
            }
            engine.getRuntimeService().deleteProcessInstance(instance.getFlowableInstanceId(), deleteReason);
        } catch (FlowableException ex) {
            throw new BusinessException(WorkflowErrorCode.WF_FLOWABLE_ERROR, ex);
        }
    }

    private Map<String, Object> buildVariables(ProcessStartCmd cmd, long instanceId, TenantContext ctx) {
        Map<String, Object> variables = new LinkedHashMap<>();
        variables.put("instanceId", instanceId);
        variables.put("initiatorId", ctx.userId());
        variables.put("orgId", ctx.orgId());
        variables.put("bizType", cmd.bizType().trim());
        variables.put("bizId", cmd.bizId().trim());
        if (cmd.variables() != null) {
            validateVariables(cmd.variables());
            variables.putAll(cmd.variables());
        }
        return variables;
    }

    private static Map<String, Object> flattenFormData(Map<String, Object> formData) {
        Map<String, Object> flattened = new LinkedHashMap<>();
        for (Map.Entry<String, Object> entry : formData.entrySet()) {
            Object value = entry.getValue();
            if (value instanceof Map<?, ?> nested) {
                Map<String, Object> nestedForm = new LinkedHashMap<>();
                for (Map.Entry<?, ?> nestedEntry : nested.entrySet()) {
                    nestedForm.put(String.valueOf(nestedEntry.getKey()), nestedEntry.getValue());
                }
                flattened.putAll(flattenFormData(nestedForm));
            } else if (entry.getKey() != null && !entry.getKey().isBlank()) {
                flattened.put(entry.getKey(), value);
            }
        }
        return flattened;
    }

    private static void validateVariables(Map<String, Object> variables) {
        for (Map.Entry<String, Object> entry : variables.entrySet()) {
            if (entry.getKey() == null || entry.getKey().isBlank()) {
                throw new BusinessException(WorkflowErrorCode.WF_VARIABLE_INVALID, "流程变量名不能为空");
            }
            Object value = entry.getValue();
            if (value instanceof Map<?, ?>) {
                throw new BusinessException(WorkflowErrorCode.WF_VARIABLE_INVALID,
                        "流程变量值不支持对象: " + entry.getKey());
            }
            if (value instanceof List<?> list) {
                for (Object item : list) {
                    if (item instanceof Map<?, ?> || item instanceof List<?>) {
                        throw new BusinessException(WorkflowErrorCode.WF_VARIABLE_INVALID,
                                "流程变量数组只支持标量: " + entry.getKey());
                    }
                }
            }
        }
    }

    private Set<Long> relatedInstanceIds(Long userId) {
        Set<Long> related = new LinkedHashSet<>();
        if (userId == null) {
            return related;
        }
        List<Object> values = taskMapper.selectObjs(new LambdaQueryWrapper<ProcessTask>()
                .select(ProcessTask::getInstanceId)
                .eq(ProcessTask::getAssigneeId, userId));
        for (Object value : values) {
            if (value instanceof Number number) {
                related.add(number.longValue());
            }
        }
        return related;
    }

    private static void validateStartCmd(ProcessStartCmd cmd) {
        if (cmd == null) {
            throw new BusinessException(ErrorCode.PARAM_INVALID, "发起命令不能为空");
        }
        requireText(cmd.defKey(), "defKey");
        requireText(cmd.bizType(), "bizType");
        requireText(cmd.bizId(), "bizId");
        requireText(cmd.title(), "title");
        if (cmd.title().trim().length() > MAX_TITLE_LENGTH) {
            throw new BusinessException(ErrorCode.PARAM_INVALID, "title 过长");
        }
        if (cmd.bizId().trim().length() > MAX_BIZ_ID_LENGTH) {
            throw new BusinessException(ErrorCode.PARAM_INVALID, "bizId 过长");
        }
        if (cmd.bizUrl() != null && cmd.bizUrl().trim().length() > MAX_BIZ_URL_LENGTH) {
            throw new BusinessException(ErrorCode.PARAM_INVALID, "bizUrl 过长");
        }
    }

    private static void requireText(String value, String field) {
        if (value == null || value.isBlank()) {
            throw new BusinessException(ErrorCode.PARAM_INVALID, field + " 不能为空");
        }
    }
}
