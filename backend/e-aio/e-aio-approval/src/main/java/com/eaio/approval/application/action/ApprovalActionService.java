package com.eaio.approval.application.action;

import java.time.Instant;
import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

import com.eaio.approval.api.ApprovalErrorCode;
import com.eaio.audit.api.AuditAction;
import com.eaio.audit.api.AuditLog;
import com.eaio.approval.api.dto.ApprovalActionCmd;
import com.eaio.approval.api.dto.ApprovalActionResultDTO;
import com.eaio.approval.api.dto.ApprovalAddSignCmd;
import com.eaio.approval.api.dto.ApprovalTransferCmd;
import com.eaio.approval.application.ApprovalAccessChecker;
import com.eaio.approval.application.record.ApprovalRecordService;
import com.eaio.approval.domain.record.ApprovalRecord;
import com.eaio.common.api.ErrorCode;
import com.eaio.common.exception.BusinessException;
import com.eaio.common.json.JsonUtils;
import com.eaio.iam.api.TenantCtxProvider;
import com.eaio.iam.api.dto.TenantContext;
import com.eaio.platform.api.FileApi;
import com.eaio.platform.api.dto.FileDTO;
import com.eaio.workflow.api.ProcessApi;
import com.eaio.workflow.api.TaskApi;
import com.eaio.workflow.api.WorkflowErrorCode;
import com.eaio.workflow.api.dto.ProcessInstanceDTO;
import com.eaio.workflow.api.dto.TaskAction;
import com.eaio.workflow.api.dto.TaskAddSignCmd;
import com.eaio.workflow.api.dto.TaskCompleteCmd;
import com.eaio.workflow.api.dto.TaskCompleteResult;
import com.eaio.workflow.api.dto.TaskDTO;
import com.eaio.workflow.api.dto.TaskTransferCmd;
import org.springframework.beans.factory.ObjectProvider;
import org.springframework.boot.autoconfigure.condition.ConditionalOnProperty;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

@Service
@ConditionalOnProperty(name = "spring.datasource.url")
public class ApprovalActionService {

    private static final int MAX_COMMENT_LENGTH = 1000;
    private static final String SOURCE = "APPROVAL";

    private final ApprovalAccessChecker accessChecker;
    private final ApprovalRecordService recordService;
    private final ApprovalActionMapper actionMapper;
    private final TaskApi taskApi;
    private final ProcessApi processApi;
    private final ObjectProvider<FileApi> fileApiProvider;
    private final TenantCtxProvider tenantCtxProvider;

    public ApprovalActionService(ApprovalAccessChecker accessChecker, ApprovalRecordService recordService,
            ApprovalActionMapper actionMapper, TaskApi taskApi, ProcessApi processApi,
            ObjectProvider<FileApi> fileApiProvider, TenantCtxProvider tenantCtxProvider) {
        this.accessChecker = accessChecker;
        this.recordService = recordService;
        this.actionMapper = actionMapper;
        this.taskApi = taskApi;
        this.processApi = processApi;
        this.fileApiProvider = fileApiProvider;
        this.tenantCtxProvider = tenantCtxProvider;
    }

    @Transactional(rollbackFor = Exception.class)
    @AuditLog(module = "approval", action = AuditAction.APPROVE, objectType = "approval_record",
            objectId = "#cmd.taskId()", summary = "'同意审批任务 ' + #cmd.taskId()")
    public ApprovalActionResultDTO approve(ApprovalActionCmd cmd) {
        return complete(cmd, TaskAction.APPROVE);
    }

    @Transactional(rollbackFor = Exception.class)
    @AuditLog(module = "approval", action = AuditAction.REJECT, objectType = "approval_record",
            objectId = "#cmd.taskId()", summary = "'驳回审批任务 ' + #cmd.taskId()")
    public ApprovalActionResultDTO reject(ApprovalActionCmd cmd) {
        return complete(cmd, TaskAction.REJECT);
    }

    private ApprovalActionResultDTO complete(ApprovalActionCmd cmd, TaskAction action) {
        TenantContext ctx = tenantCtxProvider.require();
        if (cmd == null || cmd.taskId() == null) {
            throw new BusinessException(ErrorCode.PARAM_INVALID, "审批动作缺少任务ID");
        }
        TaskContext tc = requireActionTask(cmd.taskId(), ctx);
        String comment = normalizeComment(cmd.comment());
        if (action == TaskAction.REJECT && comment == null) {
            throw new BusinessException(ApprovalErrorCode.APR_COMMENT_REQUIRED, "驳回必须填写审批意见");
        }
        requireCommentLength(comment);
        List<Long> attachments = validateAttachments(cmd.attachmentIds(), ctx);

        ApprovalRecord record = buildRecord(tc, action == TaskAction.APPROVE ? "APPROVE" : "REJECT", ctx, comment,
                attachments, cmd.formData());
        recordService.append(record);

        TaskCompleteCmd workflowCmd = new TaskCompleteCmd(cmd.taskId(), action, comment, cmd.attachmentIds(),
                cmd.formData(), cmd.variables(), cmd.version());
        TaskCompleteResult result;
        try {
            result = taskApi.complete(workflowCmd);
        } catch (BusinessException ex) {
            throw mapActionError(ex);
        }
        if (result == null) {
            return new ApprovalActionResultDTO(tc.instance.id(), cmd.taskId(), false, tc.instance.status(), null);
        }
        return actionMapper.toActionResult(result);
    }

    @Transactional(rollbackFor = Exception.class)
    @AuditLog(module = "approval", action = AuditAction.UPDATE, objectType = "approval_record",
            objectId = "#cmd.taskId()", summary = "'转办审批任务 ' + #cmd.taskId()")
    public void transfer(ApprovalTransferCmd cmd) {
        TenantContext ctx = tenantCtxProvider.require();
        if (cmd == null || cmd.taskId() == null || cmd.targetUserId() == null) {
            throw new BusinessException(ErrorCode.PARAM_INVALID, "转办命令不完整");
        }
        TaskContext tc = requireActionTask(cmd.taskId(), ctx);
        if (cmd.targetUserId().equals(Long.valueOf(ctx.userId()))) {
            throw new BusinessException(ApprovalErrorCode.APR_ACTION_NOT_ALLOWED, "转办目标不能是当前办理人");
        }
        String comment = normalizeComment(cmd.comment());
        requireCommentLength(comment);

        Map<String, Object> detail = new LinkedHashMap<>();
        detail.put("from", tc.task.assigneeId());
        detail.put("to", cmd.targetUserId());
        ApprovalRecord record = buildRecord(tc, "TRANSFER", ctx, comment, List.of(), null);
        record.setDetail(JsonUtils.toJson(detail));
        recordService.append(record);

        try {
            taskApi.transfer(new TaskTransferCmd(cmd.taskId(), cmd.targetUserId(), comment, cmd.version()));
        } catch (BusinessException ex) {
            throw mapActionError(ex);
        }
    }

    @Transactional(rollbackFor = Exception.class)
    @AuditLog(module = "approval", action = AuditAction.UPDATE, objectType = "approval_record",
            objectId = "#cmd.taskId()", summary = "'加签审批任务 ' + #cmd.taskId()")
    public void addSign(ApprovalAddSignCmd cmd) {
        TenantContext ctx = tenantCtxProvider.require();
        if (cmd == null || cmd.taskId() == null || cmd.userId() == null) {
            throw new BusinessException(ErrorCode.PARAM_INVALID, "加签命令不完整");
        }
        TaskContext tc = requireActionTask(cmd.taskId(), ctx);
        if (cmd.userId().equals(Long.valueOf(ctx.userId()))) {
            throw new BusinessException(ApprovalErrorCode.APR_ACTION_NOT_ALLOWED, "加签目标不能是当前办理人");
        }
        String comment = normalizeComment(cmd.comment());
        requireCommentLength(comment);

        Map<String, Object> detail = new LinkedHashMap<>();
        detail.put("userId", cmd.userId());
        ApprovalRecord record = buildRecord(tc, "ADD_SIGN", ctx, comment, List.of(), null);
        record.setDetail(JsonUtils.toJson(detail));
        recordService.append(record);

        try {
            taskApi.addSign(new TaskAddSignCmd(cmd.taskId(), cmd.userId(), comment, cmd.version()));
        } catch (BusinessException ex) {
            throw mapActionError(ex);
        }
    }

    @Transactional(rollbackFor = Exception.class)
    @AuditLog(module = "approval", action = AuditAction.UPDATE, objectType = "approval_record",
            objectId = "#taskId", summary = "'催办审批任务 ' + #taskId")
    public void urge(long taskId) {
        TenantContext ctx = tenantCtxProvider.require();
        TaskDTO task = loadTask(taskId);
        if (!SOURCE.equals(task.source())) {
            throw new BusinessException(ApprovalErrorCode.APR_ACTION_NOT_ALLOWED, "仅审批流程任务可催办");
        }
        ProcessInstanceDTO instance = loadInstance(task.instanceId());
        if (!SOURCE.equals(instance.source())) {
            throw new BusinessException(ApprovalErrorCode.APR_ACTION_NOT_ALLOWED, "仅审批流程任务可催办");
        }
        if (!"RUNNING".equals(instance.status())) {
            throw new BusinessException(ApprovalErrorCode.APR_ACTION_NOT_ALLOWED, "实例状态不允许催办");
        }
        List<TaskDTO> tasks = loadInstanceTasks(instance.id());
        requireUrgeAllowed(instance, task, tasks, ctx);

        ApprovalRecord record = new ApprovalRecord();
        record.setInstanceId(instance.id());
        record.setTaskId(task.id());
        record.setNodeKey(task.nodeKey());
        record.setNodeName(task.nodeName());
        record.setAction("URGE");
        record.setOperatorId(ctx.userId());
        record.setOperatorOrgId(ctx.orgId());
        record.setCreatedAt(Instant.now());
        recordService.append(record);

        try {
            taskApi.urge(taskId);
        } catch (BusinessException ex) {
            throw mapActionError(ex);
        }
    }

    @Transactional(rollbackFor = Exception.class)
    @AuditLog(module = "approval", action = AuditAction.UPDATE, objectType = "approval_record",
            objectId = "#instanceId", summary = "'撤回审批实例 ' + #instanceId")
    public void withdraw(long instanceId, String reason) {
        TenantContext ctx = tenantCtxProvider.require();
        ProcessInstanceDTO instance = loadInstance(instanceId);
        if (!SOURCE.equals(instance.source())) {
            throw new BusinessException(ApprovalErrorCode.APR_INSTANCE_NOT_FOUND,
                    "审批实例不存在: " + instanceId);
        }
        if (reason != null && reason.length() > MAX_COMMENT_LENGTH) {
            throw new BusinessException(ErrorCode.PARAM_INVALID, "撤回原因长度不能超过 1000");
        }
        if (!Long.valueOf(ctx.userId()).equals(instance.initiatorId())) {
            throw new BusinessException(ApprovalErrorCode.APR_ACTION_NOT_ALLOWED, "仅发起人可撤回审批");
        }
        if (!"RUNNING".equals(instance.status())) {
            throw new BusinessException(ApprovalErrorCode.APR_ACTION_NOT_ALLOWED, "实例状态不允许撤回");
        }
        List<TaskDTO> tasks = loadInstanceTasks(instanceId);
        boolean taskDone = tasks.stream().anyMatch(t -> "COMPLETED".equals(t.status())
                && ("APPROVE".equals(t.action()) || "REJECT".equals(t.action())));
        if (taskDone) {
            throw new BusinessException(ApprovalErrorCode.APR_ACTION_NOT_ALLOWED, "已有任务完成，不允许撤回");
        }

        ApprovalRecord record = new ApprovalRecord();
        record.setInstanceId(instanceId);
        record.setTaskId(null);
        record.setNodeKey("START");
        record.setNodeName("撤回");
        record.setAction("WITHDRAW");
        record.setOperatorId(ctx.userId());
        record.setOperatorOrgId(ctx.orgId());
        record.setComment(reason);
        record.setCreatedAt(Instant.now());
        recordService.append(record);

        try {
            processApi.withdraw(instanceId, reason);
        } catch (BusinessException ex) {
            throw mapActionError(ex);
        }
    }

    private TaskContext requireActionTask(long taskId, TenantContext ctx) {
        TaskDTO task = loadTask(taskId);
        if (!SOURCE.equals(task.source())) {
            throw new BusinessException(ApprovalErrorCode.APR_ACTION_NOT_ALLOWED, "仅审批流程任务可执行审批动作");
        }
        if (!Long.valueOf(ctx.userId()).equals(task.assigneeId())) {
            throw new BusinessException(ApprovalErrorCode.APR_ACTION_NOT_ALLOWED, "非当前办理人");
        }
        if (!"PENDING".equals(task.status())) {
            throw new BusinessException(ApprovalErrorCode.APR_ACTION_NOT_ALLOWED, "任务已处理: " + task.status());
        }
        ProcessInstanceDTO instance = loadInstance(task.instanceId());
        if (!SOURCE.equals(instance.source())) {
            throw new BusinessException(ApprovalErrorCode.APR_ACTION_NOT_ALLOWED, "仅审批流程任务可执行审批动作");
        }
        if (!"RUNNING".equals(instance.status())) {
            throw new BusinessException(ApprovalErrorCode.APR_ACTION_NOT_ALLOWED, "实例状态不允许审批动作");
        }
        return new TaskContext(task, instance);
    }

    private void requireUrgeAllowed(ProcessInstanceDTO instance, TaskDTO task, List<TaskDTO> tasks,
            TenantContext ctx) {
        if (ctx.superAdmin() || Long.valueOf(ctx.userId()).equals(instance.initiatorId())
                || Long.valueOf(ctx.userId()).equals(task.assigneeId())) {
            return;
        }
        if (tasks.stream().anyMatch(t -> Long.valueOf(ctx.userId()).equals(t.assigneeId()))) {
            return;
        }
        if ((accessChecker.hasTaskAllAuthority() || accessChecker.hasInstanceAllAuthority())
                && accessChecker.orgInSubtree(instance.orgId(), ctx)) {
            return;
        }
        throw new BusinessException(ApprovalErrorCode.APR_ACTION_NOT_ALLOWED, "无权催办该审批任务");
    }

    private TaskDTO loadTask(long taskId) {
        try {
            TaskDTO task = taskApi.get(taskId);
            if (task == null) {
                throw new BusinessException(ApprovalErrorCode.APR_ACTION_NOT_ALLOWED, "任务不存在: " + taskId);
            }
            return task;
        } catch (BusinessException ex) {
            if (ex.getCode() == WorkflowErrorCode.WF_TASK_NOT_FOUND.getCode()) {
                throw new BusinessException(ApprovalErrorCode.APR_ACTION_NOT_ALLOWED, "任务不存在: " + taskId, ex);
            }
            if (ex.getCode() == ErrorCode.FORBIDDEN.getCode()) {
                throw new BusinessException(ApprovalErrorCode.APR_VIEW_DENIED, "无权访问该审批任务: " + taskId, ex);
            }
            throw ex;
        }
    }

    private ProcessInstanceDTO loadInstance(long instanceId) {
        try {
            ProcessInstanceDTO instance = processApi.get(instanceId);
            if (instance == null) {
                throw new BusinessException(ApprovalErrorCode.APR_INSTANCE_NOT_FOUND,
                        "审批实例不存在: " + instanceId);
            }
            return instance;
        } catch (BusinessException ex) {
            if (ex.getCode() == WorkflowErrorCode.WF_INSTANCE_NOT_FOUND.getCode()) {
                throw new BusinessException(ApprovalErrorCode.APR_INSTANCE_NOT_FOUND,
                        "审批实例不存在: " + instanceId, ex);
            }
            if (ex.getCode() == ErrorCode.FORBIDDEN.getCode()) {
                throw new BusinessException(ApprovalErrorCode.APR_VIEW_DENIED,
                        "无权访问该审批实例: " + instanceId, ex);
            }
            throw ex;
        }
    }

    private List<TaskDTO> loadInstanceTasks(long instanceId) {
        try {
            List<TaskDTO> tasks = taskApi.getByInstance(instanceId);
            return tasks == null ? List.of() : tasks;
        } catch (BusinessException ex) {
            if (ex.getCode() == ErrorCode.FORBIDDEN.getCode()) {
                throw new BusinessException(ApprovalErrorCode.APR_VIEW_DENIED,
                        "无权访问该审批实例: " + instanceId, ex);
            }
            throw ex;
        }
    }

    private BusinessException mapActionError(BusinessException ex) {
        int code = ex.getCode();
        if (code == WorkflowErrorCode.WF_TASK_STATE_CONFLICT.getCode()
                || code == WorkflowErrorCode.WF_INSTANCE_STATE_INVALID.getCode()
                || code == WorkflowErrorCode.WF_TASK_NOT_ASSIGNEE.getCode()
                || code == WorkflowErrorCode.WF_TASK_NOT_FOUND.getCode()
                || code == WorkflowErrorCode.WF_WITHDRAW_NOT_ALLOWED.getCode()) {
            return new BusinessException(ApprovalErrorCode.APR_ACTION_NOT_ALLOWED, ex.getMessage(), ex);
        }
        if (code == WorkflowErrorCode.WF_INSTANCE_NOT_FOUND.getCode()) {
            return new BusinessException(ApprovalErrorCode.APR_INSTANCE_NOT_FOUND, ex.getMessage(), ex);
        }
        if (code == ErrorCode.FORBIDDEN.getCode()) {
            return new BusinessException(ApprovalErrorCode.APR_VIEW_DENIED, ex.getMessage(), ex);
        }
        return ex;
    }

    private List<Long> validateAttachments(List<Long> attachmentIds, TenantContext ctx) {
        if (attachmentIds == null || attachmentIds.isEmpty()) {
            return List.of();
        }
        if (attachmentIds.size() > 20) {
            throw new BusinessException(ApprovalErrorCode.APR_ATTACHMENT_INVALID, "附件数量超过上限 20");
        }
        FileApi fileApi = fileApiProvider.getIfAvailable();
        if (fileApi == null) {
            throw new BusinessException(ApprovalErrorCode.APR_ATTACHMENT_INVALID, "附件服务未就绪");
        }
        boolean admin = ctx.superAdmin() || accessChecker.hasInstanceAllAuthority()
                || accessChecker.hasTaskAllAuthority();
        List<Long> validated = new ArrayList<>(attachmentIds.size());
        for (Long fileId : attachmentIds) {
            if (fileId == null) {
                throw new BusinessException(ApprovalErrorCode.APR_ATTACHMENT_INVALID, "附件ID不能为空");
            }
            FileDTO meta;
            try {
                meta = fileApi.getMeta(fileId);
            } catch (RuntimeException ex) {
                throw new BusinessException(ApprovalErrorCode.APR_ATTACHMENT_INVALID,
                        "附件不存在或已删除: " + fileId, ex);
            }
            if (meta == null) {
                throw new BusinessException(ApprovalErrorCode.APR_ATTACHMENT_INVALID,
                        "附件不存在或已删除: " + fileId);
            }
            if (!admin && !Long.valueOf(ctx.userId()).equals(meta.uploaderId())) {
                throw new BusinessException(ApprovalErrorCode.APR_ATTACHMENT_INVALID,
                        "附件非本人上传: " + fileId);
            }
            validated.add(fileId);
        }
        return validated;
    }

    private ApprovalRecord buildRecord(TaskContext tc, String action, TenantContext ctx, String comment,
            List<Long> attachments, Map<String, Object> formData) {
        ApprovalRecord record = new ApprovalRecord();
        record.setInstanceId(tc.instance.id());
        record.setTaskId(tc.task.id());
        record.setNodeKey(tc.task.nodeKey());
        record.setNodeName(tc.task.nodeName());
        record.setAction(action);
        record.setOperatorId(ctx.userId());
        record.setOperatorOrgId(ctx.orgId());
        record.setComment(comment);
        if (!attachments.isEmpty()) {
            record.setAttachmentIds(JsonUtils.toJson(attachments));
        }
        if (formData != null && !formData.isEmpty()) {
            record.setFormSnapshot(JsonUtils.toJson(formData));
        }
        record.setCreatedAt(Instant.now());
        return record;
    }

    private static String normalizeComment(String comment) {
        if (comment == null || comment.isBlank()) {
            return null;
        }
        return comment.trim();
    }

    private static void requireCommentLength(String comment) {
        if (comment != null && comment.length() > MAX_COMMENT_LENGTH) {
            throw new BusinessException(ErrorCode.PARAM_INVALID, "审批意见长度不能超过 1000");
        }
    }

    private record TaskContext(TaskDTO task, ProcessInstanceDTO instance) {
    }
}
