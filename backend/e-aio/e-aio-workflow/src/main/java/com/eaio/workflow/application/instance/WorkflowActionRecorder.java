package com.eaio.workflow.application.instance;

import java.time.Instant;
import java.util.Map;

import com.baomidou.mybatisplus.core.conditions.query.LambdaQueryWrapper;
import com.eaio.common.id.IdGenerator;
import com.eaio.common.json.JsonUtils;
import com.eaio.workflow.api.events.ProcessCompletedEvent;
import com.eaio.workflow.application.outbox.WorkflowOutboxWriter;
import com.eaio.workflow.domain.instance.ProcessAction;
import com.eaio.workflow.domain.instance.ProcessInstance;
import com.eaio.workflow.infrastructure.persistence.mapper.ProcessActionMapper;
import org.springframework.boot.autoconfigure.condition.ConditionalOnProperty;
import org.springframework.stereotype.Component;

@Component
@ConditionalOnProperty(name = "spring.datasource.url")
public class WorkflowActionRecorder {

    private static final int MAX_COMMENT_LENGTH = 1000;

    private final ProcessActionMapper actionMapper;
    private final WorkflowOutboxWriter outboxWriter;
    private final IdGenerator idGenerator;

    public WorkflowActionRecorder(ProcessActionMapper actionMapper, WorkflowOutboxWriter outboxWriter,
            IdGenerator idGenerator) {
        this.actionMapper = actionMapper;
        this.outboxWriter = outboxWriter;
        this.idGenerator = idGenerator;
    }

    public void record(ProcessInstance instance, Long taskId, String action, String nodeKey, Long operatorId,
            Long operatorOrgId, String comment, Map<String, Object> detail, Instant now) {
        ProcessAction row = new ProcessAction();
        row.setId(idGenerator.nextId());
        row.setInstanceId(instance.getId());
        row.setTaskId(taskId);
        row.setAction(action);
        row.setNodeKey(nodeKey);
        row.setOperatorId(operatorId == null ? 0L : operatorId);
        row.setOperatorOrgId(operatorOrgId);
        row.setComment(comment == null ? null : truncate(comment, MAX_COMMENT_LENGTH));
        row.setDetail(detail == null || detail.isEmpty() ? null : JsonUtils.toJson(detail));
        row.setCreatedAt(now);
        actionMapper.insert(row);
    }

    public void emitCompleted(ProcessInstance instance, Long operatorId, String reason, Instant now) {
        outboxWriter.write(new ProcessCompletedEvent(
                "process-completed:" + instance.getId(),
                now,
                instance.getId(),
                instance.getDefKey(),
                instance.getDefVersion(),
                instance.getBizType(),
                instance.getBizId(),
                instance.getSource(),
                instance.getStatus(),
                instance.getResult(),
                instance.getInitiatorId(),
                instance.getOrgId(),
                operatorId,
                reason,
                instance.getEndedAt() == null ? now : instance.getEndedAt()));
    }

    public boolean existsAction(long instanceId, String nodeKey, String action, Instant since) {
        Long count = actionMapper.selectCount(new LambdaQueryWrapper<ProcessAction>()
                .eq(ProcessAction::getInstanceId, instanceId)
                .eq(ProcessAction::getNodeKey, nodeKey)
                .eq(ProcessAction::getAction, action)
                .ge(ProcessAction::getCreatedAt, since));
        return count != null && count > 0;
    }

    public boolean hasRecentAction(long taskId, String action, Instant since) {
        Long count = actionMapper.selectCount(new LambdaQueryWrapper<ProcessAction>()
                .eq(ProcessAction::getTaskId, taskId)
                .eq(ProcessAction::getAction, action)
                .gt(ProcessAction::getCreatedAt, since));
        return count != null && count > 0;
    }

    private static String truncate(String value, int max) {
        if (value == null || value.length() <= max) {
            return value;
        }
        return value.substring(0, max);
    }
}
