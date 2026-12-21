package com.eaio.iam.application.event;

import com.baomidou.mybatisplus.core.conditions.query.LambdaQueryWrapper;
import com.baomidou.mybatisplus.core.conditions.update.LambdaUpdateWrapper;
import com.baomidou.mybatisplus.extension.plugins.pagination.Page;
import com.eaio.common.api.PageResult;
import com.eaio.common.exception.BusinessException;
import com.eaio.iam.api.IamErrorCode;
import com.eaio.iam.api.dto.EventOutboxDTO;
import com.eaio.iam.api.dto.EventQuery;
import com.eaio.iam.infrastructure.persistence.entity.EventOutbox;
import com.eaio.iam.infrastructure.persistence.mapper.EventOutboxMapper;
import org.springframework.boot.autoconfigure.condition.ConditionalOnProperty;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.time.Instant;
import java.util.List;

@Service
@ConditionalOnProperty(name = "spring.datasource.url")
public class EventServiceImpl {

    private final EventOutboxMapper outboxMapper;

    public EventServiceImpl(EventOutboxMapper outboxMapper) {
        this.outboxMapper = outboxMapper;
    }

    public PageResult<EventOutboxDTO> getPage(EventQuery query) {
        int pageNum = Math.max(1, query == null ? 1 : query.pageNum());
        int pageSize = Math.min(200, Math.max(1, query == null ? 20 : query.pageSize()));
        LambdaQueryWrapper<EventOutbox> wrapper = new LambdaQueryWrapper<>();
        if (query != null) {
            if (query.status() != null && !query.status().isBlank()) {
                wrapper.eq(EventOutbox::getStatus, query.status().trim());
            }
            if (query.eventType() != null && !query.eventType().isBlank()) {
                wrapper.eq(EventOutbox::getEventType, query.eventType().trim());
            }
            if (query.from() != null) {
                wrapper.ge(EventOutbox::getOccurredAt, query.from());
            }
            if (query.to() != null) {
                wrapper.le(EventOutbox::getOccurredAt, query.to());
            }
            applyOrder(wrapper, query.orderBy());
        } else {
            wrapper.orderByDesc(EventOutbox::getOccurredAt);
        }
        Page<EventOutbox> page = outboxMapper.selectPage(new Page<>(pageNum, pageSize), wrapper);
        List<EventOutboxDTO> records = page.getRecords().stream().map(this::toDto).toList();
        return PageResult.from(pageNum, pageSize, page.getTotal(), records);
    }

    @Transactional
    public void retry(String eventId) {
        if (eventId == null || eventId.isBlank()) {
            throw new BusinessException(IamErrorCode.EVENT_PUBLISH_FAILED, "eventId 不能为空");
        }
        EventOutbox row = outboxMapper.selectOne(new LambdaQueryWrapper<EventOutbox>()
                .eq(EventOutbox::getEventId, eventId.trim())
                .last("LIMIT 1"));
        if (row == null) {
            throw new BusinessException(IamErrorCode.EVENT_PUBLISH_FAILED, "事件不存在");
        }
        if (!"DEAD".equals(row.getStatus())) {
            throw new BusinessException(IamErrorCode.EVENT_PUBLISH_FAILED,
                    "仅 DEAD 状态事件可重投，当前状态: " + row.getStatus());
        }
        Instant now = Instant.now();
        outboxMapper.update(null, new LambdaUpdateWrapper<EventOutbox>()
                .eq(EventOutbox::getId, row.getId())
                .set(EventOutbox::getStatus, "PENDING")
                .set(EventOutbox::getRetryCount, 0)
                .set(EventOutbox::getNextRetryAt, now)
                .set(EventOutbox::getLastError, null)
                .set(EventOutbox::getPublishedAt, null)
                .set(EventOutbox::getAwaitingConsumer, false));
    }

    private EventOutboxDTO toDto(EventOutbox row) {
        return new EventOutboxDTO(row.getEventId(), row.getEventType(), row.getAggregateType(),
                row.getAggregateId(), row.getPayloadJson(), row.getStatus(), row.getOccurredAt(),
                row.getOrgId(), row.getOperatorId(), row.getRetryCount() == null ? 0 : row.getRetryCount(),
                row.getNextRetryAt(), row.getPublishedAt(), row.getLastError(),
                row.getAwaitingConsumer(), row.getCreatedAt());
    }

    private void applyOrder(LambdaQueryWrapper<EventOutbox> wrapper, String orderBy) {
        if (orderBy == null || orderBy.isBlank()) {
            wrapper.orderByDesc(EventOutbox::getOccurredAt);
            return;
        }
        String spec = orderBy.trim();
        boolean asc = true;
        if (spec.startsWith("-")) {
            asc = false;
            spec = spec.substring(1).trim();
        }
        String[] parts = spec.split(",");
        if (parts.length > 1) {
            asc = "asc".equalsIgnoreCase(parts[1].trim());
            spec = parts[0].trim();
        }
        switch (spec) {
            case "eventType", "event_type" -> {
                if (asc) {
                    wrapper.orderByAsc(EventOutbox::getEventType);
                } else {
                    wrapper.orderByDesc(EventOutbox::getEventType);
                }
            }
            case "status" -> {
                if (asc) {
                    wrapper.orderByAsc(EventOutbox::getStatus);
                } else {
                    wrapper.orderByDesc(EventOutbox::getStatus);
                }
            }
            case "retryCount", "retry_count" -> {
                if (asc) {
                    wrapper.orderByAsc(EventOutbox::getRetryCount);
                } else {
                    wrapper.orderByDesc(EventOutbox::getRetryCount);
                }
            }
            case "createdAt", "created_at" -> {
                if (asc) {
                    wrapper.orderByAsc(EventOutbox::getCreatedAt);
                } else {
                    wrapper.orderByDesc(EventOutbox::getCreatedAt);
                }
            }
            case "occurredAt", "occurred_at" -> {
                if (asc) {
                    wrapper.orderByAsc(EventOutbox::getOccurredAt);
                } else {
                    wrapper.orderByDesc(EventOutbox::getOccurredAt);
                }
            }
            default -> wrapper.orderByDesc(EventOutbox::getOccurredAt);
        }
    }
}
