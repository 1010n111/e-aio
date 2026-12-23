package com.eaio.workflow.application.outbox;

import java.time.Instant;
import java.util.List;

import com.baomidou.mybatisplus.core.conditions.query.LambdaQueryWrapper;
import com.baomidou.mybatisplus.core.conditions.update.LambdaUpdateWrapper;
import com.baomidou.mybatisplus.extension.plugins.pagination.Page;
import com.eaio.audit.api.AuditAction;
import com.eaio.audit.api.AuditLog;
import com.eaio.audit.api.AuditMode;
import com.eaio.common.api.ErrorCode;
import com.eaio.common.api.PageResult;
import com.eaio.common.exception.BusinessException;
import com.eaio.workflow.api.WorkflowErrorCode;
import com.eaio.workflow.api.dto.OutboxEventDTO;
import com.eaio.workflow.api.dto.OutboxEventQuery;
import com.eaio.workflow.domain.outbox.WorkflowOutboxEvent;
import com.eaio.workflow.infrastructure.persistence.mapper.WorkflowOutboxEventMapper;
import org.springframework.boot.autoconfigure.condition.ConditionalOnProperty;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

@Service
@ConditionalOnProperty(name = "spring.datasource.url")
public class WorkflowOutboxService {

    private static final String DEAD = "DEAD";
    private static final String PENDING = "PENDING";

    private final WorkflowOutboxEventMapper outboxMapper;

    public WorkflowOutboxService(WorkflowOutboxEventMapper outboxMapper) {
        this.outboxMapper = outboxMapper;
    }

    @Transactional(readOnly = true)
    public PageResult<OutboxEventDTO> getPage(OutboxEventQuery query) {
        int pageNum = query == null || query.pageNum() <= 0 ? 1 : query.pageNum();
        int pageSize = query == null || query.pageSize() <= 0 ? 20 : Math.min(query.pageSize(), 200);
        LambdaQueryWrapper<WorkflowOutboxEvent> wrapper = new LambdaQueryWrapper<>();
        if (query != null) {
            if (query.eventType() != null && !query.eventType().isBlank()) {
                wrapper.eq(WorkflowOutboxEvent::getEventType, query.eventType().trim());
            }
            if (query.status() != null && !query.status().isBlank()) {
                wrapper.eq(WorkflowOutboxEvent::getStatus, query.status().trim());
            }
            if (query.from() != null) {
                wrapper.ge(WorkflowOutboxEvent::getOccurredAt, query.from());
            }
            if (query.to() != null) {
                wrapper.le(WorkflowOutboxEvent::getOccurredAt, query.to());
            }
        }
        wrapper.orderByDesc(WorkflowOutboxEvent::getOccurredAt).orderByDesc(WorkflowOutboxEvent::getId);
        Page<WorkflowOutboxEvent> page = outboxMapper.selectPage(new Page<>(pageNum, pageSize), wrapper);
        List<OutboxEventDTO> records = page.getRecords().stream()
                .map(row -> new OutboxEventDTO(row.getId(), row.getEventId(), row.getEventType(), row.getStatus(),
                        row.getRetryCount(), row.getLastError(), row.getOccurredAt(), row.getPublishedAt()))
                .toList();
        return PageResult.from(pageNum, pageSize, page.getTotal(), records);
    }

    @Transactional(rollbackFor = Exception.class)
    @AuditLog(module = "workflow", action = AuditAction.CONFIG, mode = AuditMode.STRONG,
            objectType = "workflow_outbox", objectId = "#id", summary = "'重投流程发件箱事件 ' + #id")
    public void retry(long id) {
        WorkflowOutboxEvent row = outboxMapper.selectById(id);
        if (row == null) {
            throw new BusinessException(ErrorCode.DATA_NOT_FOUND, "发件箱事件不存在: " + id);
        }
        if (!DEAD.equals(row.getStatus())) {
            throw new BusinessException(WorkflowErrorCode.WF_ERROR, "仅 DEAD 状态事件可重投: " + id);
        }
        int updated = outboxMapper.update(null, new LambdaUpdateWrapper<WorkflowOutboxEvent>()
                .eq(WorkflowOutboxEvent::getId, id)
                .eq(WorkflowOutboxEvent::getStatus, DEAD)
                .set(WorkflowOutboxEvent::getStatus, PENDING)
                .set(WorkflowOutboxEvent::getRetryCount, 0)
                .set(WorkflowOutboxEvent::getNextRetryAt, Instant.now())
                .set(WorkflowOutboxEvent::getLastError, null)
                .set(WorkflowOutboxEvent::getPublishedAt, null)
                .set(WorkflowOutboxEvent::getAwaitingConsumer, false));
        if (updated != 1) {
            throw new BusinessException(WorkflowErrorCode.WF_ERROR, "事件状态已变化，无法重投: " + id);
        }
    }
}
