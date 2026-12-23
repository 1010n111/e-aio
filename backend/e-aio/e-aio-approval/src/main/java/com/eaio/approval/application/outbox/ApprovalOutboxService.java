package com.eaio.approval.application.outbox;

import java.time.Instant;
import java.util.List;

import com.baomidou.mybatisplus.core.conditions.query.LambdaQueryWrapper;
import com.baomidou.mybatisplus.core.conditions.update.LambdaUpdateWrapper;
import com.baomidou.mybatisplus.extension.plugins.pagination.Page;
import com.eaio.approval.api.ApprovalErrorCode;
import com.eaio.approval.api.dto.OutboxEventDTO;
import com.eaio.approval.api.dto.OutboxEventQuery;
import com.eaio.approval.domain.outbox.ApprovalOutboxEvent;
import com.eaio.approval.infrastructure.persistence.mapper.ApprovalOutboxEventMapper;
import com.eaio.audit.api.AuditAction;
import com.eaio.audit.api.AuditLog;
import com.eaio.audit.api.AuditMode;
import com.eaio.common.api.ErrorCode;
import com.eaio.common.api.PageResult;
import com.eaio.common.exception.BusinessException;
import org.springframework.boot.autoconfigure.condition.ConditionalOnProperty;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

@Service
@ConditionalOnProperty(name = "spring.datasource.url")
public class ApprovalOutboxService {

    private static final String DEAD = "DEAD";
    private static final String PENDING = "PENDING";

    private final ApprovalOutboxEventMapper outboxMapper;

    public ApprovalOutboxService(ApprovalOutboxEventMapper outboxMapper) {
        this.outboxMapper = outboxMapper;
    }

    @Transactional(readOnly = true)
    public PageResult<OutboxEventDTO> getPage(OutboxEventQuery query) {
        int pageNum = query == null || query.pageNum() <= 0 ? 1 : query.pageNum();
        int pageSize = query == null || query.pageSize() <= 0 ? 20 : Math.min(query.pageSize(), 200);
        LambdaQueryWrapper<ApprovalOutboxEvent> wrapper = new LambdaQueryWrapper<>();
        if (query != null) {
            if (query.eventType() != null && !query.eventType().isBlank()) {
                wrapper.eq(ApprovalOutboxEvent::getEventType, query.eventType().trim());
            }
            if (query.status() != null && !query.status().isBlank()) {
                wrapper.eq(ApprovalOutboxEvent::getStatus, query.status().trim());
            }
            if (query.from() != null) {
                wrapper.ge(ApprovalOutboxEvent::getOccurredAt, query.from());
            }
            if (query.to() != null) {
                wrapper.le(ApprovalOutboxEvent::getOccurredAt, query.to());
            }
        }
        wrapper.orderByDesc(ApprovalOutboxEvent::getOccurredAt).orderByDesc(ApprovalOutboxEvent::getId);
        Page<ApprovalOutboxEvent> page = outboxMapper.selectPage(new Page<>(pageNum, pageSize), wrapper);
        List<OutboxEventDTO> records = page.getRecords().stream()
                .map(row -> new OutboxEventDTO(row.getId(), row.getEventId(), row.getEventType(), row.getStatus(),
                        row.getRetryCount(), row.getLastError(), row.getOccurredAt(), row.getPublishedAt()))
                .toList();
        return PageResult.from(pageNum, pageSize, page.getTotal(), records);
    }

    @Transactional(rollbackFor = Exception.class)
    @AuditLog(module = "approval", action = AuditAction.CONFIG, mode = AuditMode.STRONG,
            objectType = "approval_outbox", objectId = "#id", summary = "'重投审批发件箱事件 ' + #id")
    public void retry(long id) {
        ApprovalOutboxEvent row = outboxMapper.selectById(id);
        if (row == null) {
            throw new BusinessException(ErrorCode.DATA_NOT_FOUND, "发件箱事件不存在: " + id);
        }
        if (!DEAD.equals(row.getStatus())) {
            throw new BusinessException(ApprovalErrorCode.APR_ACTION_NOT_ALLOWED,
                    "仅 DEAD 状态事件可重投: " + id);
        }
        int updated = outboxMapper.update(null, new LambdaUpdateWrapper<ApprovalOutboxEvent>()
                .eq(ApprovalOutboxEvent::getId, id)
                .eq(ApprovalOutboxEvent::getStatus, DEAD)
                .set(ApprovalOutboxEvent::getStatus, PENDING)
                .set(ApprovalOutboxEvent::getRetryCount, 0)
                .set(ApprovalOutboxEvent::getNextRetryAt, Instant.now())
                .set(ApprovalOutboxEvent::getLastError, null)
                .set(ApprovalOutboxEvent::getPublishedAt, null)
                .set(ApprovalOutboxEvent::getAwaitingConsumer, false));
        if (updated != 1) {
            throw new BusinessException(ApprovalErrorCode.APR_ACTION_NOT_ALLOWED,
                    "事件状态已变化，无法重投: " + id);
        }
    }
}
