package com.eaio.workflow.application.timeout;

import java.time.Duration;
import java.time.Instant;
import java.util.HashSet;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Set;

import com.baomidou.mybatisplus.core.conditions.query.LambdaQueryWrapper;
import com.eaio.common.exception.BusinessException;
import com.eaio.iam.api.DirectoryApi;
import com.eaio.iam.api.OrgApi;
import com.eaio.iam.api.SoDCheckApi;
import com.eaio.iam.api.UserApi;
import com.eaio.iam.api.dto.OrgNodeDTO;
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
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.beans.factory.ObjectProvider;
import org.springframework.boot.autoconfigure.condition.ConditionalOnProperty;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

@Service
@ConditionalOnProperty(name = "spring.datasource.url")
public class TimeoutTaskProcessor {

    private static final String PENDING = "PENDING";
    private static final String RUNNING = "RUNNING";
    private static final String REMIND = "REMIND";
    private static final String ESCALATE = "ESCALATE";
    private static final long SYSTEM_OPERATOR = 0L;
    private static final int MAX_NOTICE_TITLE_LENGTH = 200;
    private static final Duration NOTICE_EXPIRE = Duration.ofDays(7);

    private static final Logger log = LoggerFactory.getLogger(TimeoutTaskProcessor.class);

    private final ProcessTaskMapper taskMapper;
    private final ProcessInstanceMapper instanceMapper;
    private final ProcessNodeMapper nodeMapper;
    private final ProcessDefinitionMapper definitionMapper;
    private final ObjectProvider<ProcessEngine> processEngineProvider;
    private final ObjectProvider<DirectoryApi> directoryApiProvider;
    private final ObjectProvider<OrgApi> orgApiProvider;
    private final ObjectProvider<UserApi> userApiProvider;
    private final ObjectProvider<SoDCheckApi> sodCheckApiProvider;
    private final ObjectProvider<NoticeApi> noticeApiProvider;
    private final CrossOrgGrantManager crossOrgGrantManager;
    private final WorkflowActionRecorder actionRecorder;

    public TimeoutTaskProcessor(ProcessTaskMapper taskMapper, ProcessInstanceMapper instanceMapper,
            ProcessNodeMapper nodeMapper, ProcessDefinitionMapper definitionMapper,
            ObjectProvider<ProcessEngine> processEngineProvider,
            ObjectProvider<DirectoryApi> directoryApiProvider, ObjectProvider<OrgApi> orgApiProvider,
            ObjectProvider<UserApi> userApiProvider, ObjectProvider<SoDCheckApi> sodCheckApiProvider,
            ObjectProvider<NoticeApi> noticeApiProvider, CrossOrgGrantManager crossOrgGrantManager,
            WorkflowActionRecorder actionRecorder) {
        this.taskMapper = taskMapper;
        this.instanceMapper = instanceMapper;
        this.nodeMapper = nodeMapper;
        this.definitionMapper = definitionMapper;
        this.processEngineProvider = processEngineProvider;
        this.directoryApiProvider = directoryApiProvider;
        this.orgApiProvider = orgApiProvider;
        this.userApiProvider = userApiProvider;
        this.sodCheckApiProvider = sodCheckApiProvider;
        this.noticeApiProvider = noticeApiProvider;
        this.crossOrgGrantManager = crossOrgGrantManager;
        this.actionRecorder = actionRecorder;
    }

    @Transactional(rollbackFor = Exception.class)
    public void process(long taskId, Instant now) {
        ProcessTask snapshot = taskMapper.selectById(taskId);
        if (snapshot == null) {
            return;
        }
        Long lockedInstance = instanceMapper.lockById(snapshot.getInstanceId());
        if (lockedInstance == null) {
            return;
        }
        ProcessInstance instance = instanceMapper.selectById(snapshot.getInstanceId());
        if (instance == null || !RUNNING.equals(instance.getStatus())) {
            return;
        }
        taskMapper.lockById(taskId);
        ProcessTask task = taskMapper.selectById(taskId);
        if (task == null || !PENDING.equals(task.getStatus())) {
            return;
        }
        if (task.getDueAt() == null || task.getDueAt().isAfter(now)) {
            return;
        }
        ProcessNode node = nodeMapper.selectOne(new LambdaQueryWrapper<ProcessNode>()
                .eq(ProcessNode::getDefinitionId, instance.getDefinitionId())
                .eq(ProcessNode::getNodeKey, task.getNodeKey())
                .last("LIMIT 1"));
        if (node == null) {
            log.warn("流程任务超时处理缺少节点定义 taskId={} nodeKey={}", task.getId(), task.getNodeKey());
            return;
        }
        String action = node.getTimeoutAction();
        if (REMIND.equals(action)) {
            remind(instance, task, node, now);
        } else if (ESCALATE.equals(action)) {
            escalate(instance, task, node, now);
        }
    }

    private void remind(ProcessInstance instance, ProcessTask task, ProcessNode node, Instant now) {
        Instant last = task.getLastRemindedAt();
        Integer interval = node.getRemindIntervalSeconds();
        if (last != null && (interval == null || last.plusSeconds(interval).isAfter(now))) {
            return;
        }
        int count = (task.getRemindCount() == null ? 0 : task.getRemindCount()) + 1;
        task.setRemindCount(count);
        task.setLastRemindedAt(now);
        task.setUpdatedAt(now);
        task.setUpdatedBy(SYSTEM_OPERATOR);
        if (taskMapper.updateById(task) == 0) {
            throw new BusinessException(WorkflowErrorCode.WF_TASK_STATE_CONFLICT, "任务状态冲突");
        }
        Map<String, Object> detail = new LinkedHashMap<>();
        detail.put("assignee", task.getAssigneeId());
        detail.put("remindCount", count);
        actionRecorder.record(instance, task.getId(), REMIND, task.getNodeKey(), SYSTEM_OPERATOR, null, null,
                detail, now);
        publishNotice(task, "审批超时提醒",
                "请尽快处理流程《" + instanceLabel(instance) + "》节点「" + nodeLabel(task) + "」的超时待办任务。",
                now);
    }

    private void escalate(ProcessInstance instance, ProcessTask task, ProcessNode node, Instant now) {
        int level = task.getEscalationLevel() == null ? 0 : task.getEscalationLevel();
        if (level > 0) {
            return;
        }
        long from = task.getAssigneeId();
        Target target = resolveTarget(task);
        if (target == null) {
            skipEscalation(instance, task, "组织链上无可升级负责人", now);
            return;
        }
        if (hasSodConflict(node, target.userId())) {
            skipEscalation(instance, task, "升级目标命中 SoD 冲突: 用户 " + target.userId(), now);
            return;
        }
        if (isTargetPending(instance, task, target.userId())) {
            skipEscalation(instance, task, "升级目标已在当前节点待办中: 用户 " + target.userId(), now);
            return;
        }
        ProcessDefinition definition = definitionMapper.selectById(instance.getDefinitionId());
        try {
            crossOrgGrantManager.grantIfNeeded(instance, definition, target.userId());
        } catch (RuntimeException ex) {
            log.warn("流程任务超时升级授权失败 taskId={} target={} 原因={}", task.getId(), target.userId(),
                    ex.getMessage());
            skipEscalation(instance, task, "跨组织授权失败: " + ex.getMessage(), now);
            return;
        }
        ProcessEngine engine = processEngineProvider.getIfAvailable();
        if (engine == null) {
            skipEscalation(instance, task, "流程引擎未就绪", now);
            return;
        }
        try {
            engine.getTaskService().setAssignee(task.getFlowableTaskId(), String.valueOf(target.userId()));
        } catch (RuntimeException ex) {
            log.warn("流程任务超时升级引擎处理失败 taskId={} 原因={}", task.getId(), ex.getMessage());
            skipEscalation(instance, task, "流程引擎升级失败: " + ex.getMessage(), now);
            return;
        }
        task.setAssigneeId(target.userId());
        task.setAssigneeOrgId(target.orgId());
        task.setEscalationLevel(1);
        task.setUpdatedAt(now);
        task.setUpdatedBy(SYSTEM_OPERATOR);
        if (taskMapper.updateById(task) == 0) {
            throw new BusinessException(WorkflowErrorCode.WF_TASK_STATE_CONFLICT, "任务状态冲突");
        }
        Map<String, Object> detail = new LinkedHashMap<>();
        detail.put("from", from);
        detail.put("to", target.userId());
        actionRecorder.record(instance, task.getId(), ESCALATE, task.getNodeKey(), SYSTEM_OPERATOR, null, null,
                detail, now);
        try {
            publishNotice(task, "审批超时升级通知",
                    "流程《" + instanceLabel(instance) + "》节点「" + nodeLabel(task) + "」已超时并升级由您处理，请尽快处理。",
                    now);
        } catch (RuntimeException ex) {
            log.warn("流程任务超时升级通知发送失败 taskId={} 原因={}", task.getId(), ex.getMessage());
        }
    }

    private void skipEscalation(ProcessInstance instance, ProcessTask task, String reason, Instant now) {
        task.setEscalationLevel(1);
        task.setUpdatedAt(now);
        task.setUpdatedBy(SYSTEM_OPERATOR);
        if (taskMapper.updateById(task) == 0) {
            throw new BusinessException(WorkflowErrorCode.WF_TASK_STATE_CONFLICT, "任务状态冲突");
        }
        Map<String, Object> detail = new LinkedHashMap<>();
        detail.put("skipped", true);
        detail.put("reason", reason);
        actionRecorder.record(instance, task.getId(), ESCALATE, task.getNodeKey(), SYSTEM_OPERATOR, null, null,
                detail, now);
        log.warn("流程任务超时升级跳过 taskId={} 原因={}", task.getId(), reason);
    }

    private Target resolveTarget(ProcessTask task) {
        DirectoryApi directoryApi = directoryApiProvider.getIfAvailable();
        OrgApi orgApi = orgApiProvider.getIfAvailable();
        if (directoryApi == null || orgApi == null) {
            return null;
        }
        Long orgId = directoryApi.getUserPrimaryOrgId(task.getAssigneeId());
        Set<Long> visited = new HashSet<>();
        while (orgId != null && visited.add(orgId)) {
            OrgNodeDTO org = orgApi.get(orgId).orElse(null);
            if (org == null) {
                break;
            }
            Long manager = org.managerUserId();
            if (manager != null && !manager.equals(task.getAssigneeId()) && isActive(manager)) {
                Long targetOrg = directoryApi.getUserPrimaryOrgId(manager);
                return new Target(manager, targetOrg == null ? org.id() : targetOrg);
            }
            orgId = org.parentId();
        }
        return null;
    }

    private boolean isActive(long userId) {
        UserApi userApi = userApiProvider.getIfAvailable();
        if (userApi == null) {
            return true;
        }
        return userApi.get(userId).map(user -> "ACTIVE".equals(user.status())).orElse(false);
    }

    private boolean hasSodConflict(ProcessNode node, long userId) {
        String permissionCode = node.getSodPermissionCode();
        if (permissionCode == null || permissionCode.isBlank()) {
            return false;
        }
        SoDCheckApi sodCheckApi = sodCheckApiProvider.getIfAvailable();
        if (sodCheckApi == null) {
            return false;
        }
        var result = sodCheckApi.check(userId, List.of(permissionCode.trim()));
        return result == null || !result.passed();
    }

    private boolean isTargetPending(ProcessInstance instance, ProcessTask task, long targetUserId) {
        List<ProcessTask> existing = taskMapper.selectList(new LambdaQueryWrapper<ProcessTask>()
                .eq(ProcessTask::getInstanceId, instance.getId())
                .eq(ProcessTask::getNodeKey, task.getNodeKey())
                .eq(ProcessTask::getStatus, PENDING)
                .eq(ProcessTask::getAssigneeId, targetUserId)
                .ne(ProcessTask::getId, task.getId()));
        return existing != null && !existing.isEmpty();
    }

    private void publishNotice(ProcessTask task, String title, String content, Instant now) {
        NoticeApi noticeApi = noticeApiProvider.getIfAvailable();
        if (noticeApi == null) {
            return;
        }
        noticeApi.publish(new NoticePublishCmd(null, truncate(title, MAX_NOTICE_TITLE_LENGTH), content, "USER",
                "USER", List.of(task.getAssigneeId()), now, now.plus(NOTICE_EXPIRE), false));
    }

    private static String instanceLabel(ProcessInstance instance) {
        return instance.getTitle() == null || instance.getTitle().isBlank()
                ? instance.getDefKey() : instance.getTitle();
    }

    private static String nodeLabel(ProcessTask task) {
        return task.getNodeName() == null || task.getNodeName().isBlank()
                ? task.getNodeKey() : task.getNodeName();
    }

    private static String truncate(String value, int max) {
        if (value == null || value.length() <= max) {
            return value;
        }
        return value.substring(0, max);
    }

    private record Target(long userId, Long orgId) {
    }
}
