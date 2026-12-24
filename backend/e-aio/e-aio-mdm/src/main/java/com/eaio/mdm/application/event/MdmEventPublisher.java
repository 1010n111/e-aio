package com.eaio.mdm.application.event;

import java.time.Instant;
import java.util.Map;

import com.baomidou.mybatisplus.core.conditions.query.LambdaQueryWrapper;
import com.baomidou.mybatisplus.core.conditions.update.LambdaUpdateWrapper;
import com.eaio.common.id.IdGenerator;
import com.eaio.common.json.JsonUtils;
import com.eaio.mdm.api.MdOperation;
import com.eaio.mdm.api.MdTypeChangeType;
import com.eaio.mdm.api.events.MasterDataChangedEvent;
import com.eaio.mdm.api.events.MasterDataTypeChangedEvent;
import com.eaio.mdm.domain.config.MdType;
import com.eaio.mdm.domain.event.MdChangeFeed;
import com.eaio.mdm.domain.event.MdOutbox;
import com.eaio.mdm.domain.instance.MdChangeLog;
import com.eaio.mdm.domain.instance.MdInstance;
import com.eaio.mdm.infrastructure.persistence.mapper.MdChangeFeedMapper;
import com.eaio.mdm.infrastructure.persistence.mapper.MdOutboxMapper;
import com.eaio.mdm.infrastructure.persistence.mapper.MdTypeMapper;
import org.springframework.boot.autoconfigure.condition.ConditionalOnProperty;
import org.springframework.stereotype.Component;

@Component
@ConditionalOnProperty(name = "spring.datasource.url")
public class MdmEventPublisher {

    static final String OUTBOX_PENDING = "PENDING";
    static final String AGGREGATE_INSTANCE = "MD_INSTANCE";
    static final String AGGREGATE_TYPE = "MD_TYPE";

    private final MdOutboxMapper outboxMapper;
    private final MdChangeFeedMapper feedMapper;
    private final MdTypeMapper typeMapper;
    private final IdGenerator idGenerator;

    public MdmEventPublisher(MdOutboxMapper outboxMapper, MdChangeFeedMapper feedMapper, MdTypeMapper typeMapper,
            IdGenerator idGenerator) {
        this.outboxMapper = outboxMapper;
        this.feedMapper = feedMapper;
        this.typeMapper = typeMapper;
        this.idGenerator = idGenerator;
    }

    public MasterDataChangedEvent publishInstanceChange(MdChangeLog log, MdInstance instance, MdOperation operation,
            Map<String, Object> afterSnapshot, Long operatorId, Long orgId, Instant now) {
        if (!effective(operation, afterSnapshot)) {
            return null;
        }
        String eventId = "mdm-changed:" + instance.getId() + ":" + log.getId();
        Object afterCode = afterSnapshot.get("code");
        String code = afterCode == null ? instance.getCode() : String.valueOf(afterCode);
        Object rawVersion = afterSnapshot.get("version");
        int version = rawVersion instanceof Number n ? n.intValue() : instance.getVersion();
        Long mergedIntoId = toLong(afterSnapshot.get("mergedIntoId"));
        Long traceOperator = operatorId != null ? operatorId : log.getOperatorId();
        MasterDataChangedEvent event = new MasterDataChangedEvent(eventId, instance.getTypeCode(), instance.getId(),
                code, operation, orgId, mergedIntoId, traceOperator, log.getTraceId(), version, now);
        String payloadJson = JsonUtils.toJson(event);
        MdOutbox outbox = new MdOutbox();
        outbox.setId(idGenerator.nextId());
        outbox.setEventId(eventId);
        outbox.setEventType(MasterDataChangedEvent.class.getSimpleName());
        outbox.setAggregateType(AGGREGATE_INSTANCE);
        outbox.setAggregateId(instance.getId());
        outbox.setPayloadJson(payloadJson);
        outbox.setStatus(OUTBOX_PENDING);
        outbox.setAttempts(0);
        outbox.setOccurredAt(now);
        outbox.setCreatedAt(now);
        outboxMapper.insert(outbox);
        MdChangeFeed feed = new MdChangeFeed();
        feed.setId(idGenerator.nextId());
        feed.setEventId(eventId);
        feed.setTypeCode(instance.getTypeCode());
        feed.setInstanceId(instance.getId());
        feed.setCode(code);
        feed.setOperation(operation.name());
        feed.setOrgId(orgId);
        feed.setPayloadJson(payloadJson);
        feed.setOccurredAt(now);
        feed.setCreatedAt(now);
        feedMapper.insert(feed);
        return event;
    }

    public MasterDataTypeChangedEvent publishTypeChanged(MdType type, MdTypeChangeType changeType, Long operatorId,
            Long orgId, Instant now) {
        int version = switch (changeType) {
            case TYPE_CREATED -> versionOf(type);
            case TYPE_UPDATED, TYPE_DISABLED -> currentVersion(type);
            default -> nextTypeVersion(type);
        };
        String eventId = "mdm-type:" + type.getCode() + ":" + version;
        MasterDataTypeChangedEvent event = new MasterDataTypeChangedEvent(eventId, type.getCode(), changeType,
                orgId, operatorId, now);
        MdOutbox outbox = new MdOutbox();
        outbox.setId(idGenerator.nextId());
        outbox.setEventId(eventId);
        outbox.setEventType(MasterDataTypeChangedEvent.class.getSimpleName());
        outbox.setAggregateType(AGGREGATE_TYPE);
        outbox.setAggregateId(type.getId());
        outbox.setPayloadJson(JsonUtils.toJson(event));
        outbox.setStatus(OUTBOX_PENDING);
        outbox.setAttempts(0);
        outbox.setOccurredAt(now);
        outbox.setCreatedAt(now);
        outboxMapper.insert(outbox);
        return event;
    }

    private int versionOf(MdType type) {
        return type.getVersion() == null ? 0 : type.getVersion();
    }

    private int nextTypeVersion(MdType type) {
        MdType locked = typeMapper.selectOne(new LambdaQueryWrapper<MdType>()
                .eq(MdType::getId, type.getId()).last("FOR UPDATE"));
        int current = locked == null ? versionOf(type) : versionOf(locked);
        int version = current + 1;
        typeMapper.update(null, new LambdaUpdateWrapper<MdType>()
                .eq(MdType::getId, type.getId()).setSql("version = version + 1"));
        return version;
    }

    private int currentVersion(MdType type) {
        MdType locked = typeMapper.selectOne(new LambdaQueryWrapper<MdType>()
                .eq(MdType::getId, type.getId()).last("FOR UPDATE"));
        return locked == null ? versionOf(type) : versionOf(locked);
    }

    private boolean effective(MdOperation operation, Map<String, Object> afterSnapshot) {
        if (operation == null || afterSnapshot == null) {
            return false;
        }
        Object status = afterSnapshot.get("status");
        if (!(status instanceof String s)) {
            return false;
        }
        return switch (s) {
            case "ACTIVE", "DISABLED", "ARCHIVED", "MERGED" -> true;
            default -> false;
        };
    }

    private Long toLong(Object value) {
        if (value instanceof Number n) {
            return n.longValue();
        }
        if (value instanceof String s && !s.isBlank()) {
            return Long.valueOf(s);
        }
        return null;
    }
}
