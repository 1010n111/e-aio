package com.eaio.mdm.application.event;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.isNull;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.verifyNoInteractions;
import static org.mockito.Mockito.when;

import java.time.Instant;
import java.util.LinkedHashMap;
import java.util.Map;

import com.baomidou.mybatisplus.core.conditions.update.LambdaUpdateWrapper;
import com.eaio.common.id.IdGenerator;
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
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.mockito.ArgumentCaptor;

class MdmEventPublisherTest {

    private MdOutboxMapper outboxMapper;
    private MdChangeFeedMapper feedMapper;
    private MdTypeMapper typeMapper;
    private IdGenerator idGenerator;
    private MdmEventPublisher publisher;
    private final Instant now = Instant.parse("2026-12-23T10:00:00Z");

    @BeforeEach
    void setUp() {
        outboxMapper = mock(MdOutboxMapper.class);
        feedMapper = mock(MdChangeFeedMapper.class);
        typeMapper = mock(MdTypeMapper.class);
        idGenerator = mock(IdGenerator.class);
        when(idGenerator.nextId()).thenReturn(1L, 2L, 3L);
        publisher = new MdmEventPublisher(outboxMapper, feedMapper, typeMapper, idGenerator);
    }

    @Test
    @DisplayName("生效状态变更发布 MasterDataChangedEvent，并同写 outbox 与 feed")
    void publishesEffectiveInstanceChange() {
        MdInstance instance = instance(10L, "ACTIVE", 2);
        MdChangeLog log = new MdChangeLog();
        log.setId(100L);
        log.setTraceId("trace-1");
        Map<String, Object> after = new LinkedHashMap<>();
        after.put("code", "M001");
        after.put("status", "ACTIVE");
        after.put("version", 2);

        MasterDataChangedEvent event = publisher.publishInstanceChange(log, instance, MdOperation.UPDATE, after,
                7L, 3L, now);

        assertThat(event.eventId()).isEqualTo("mdm-changed:10:100");
        assertThat(event.typeCode()).isEqualTo("material");
        assertThat(event.instanceId()).isEqualTo(10L);
        assertThat(event.code()).isEqualTo("M001");
        assertThat(event.operation()).isEqualTo(MdOperation.UPDATE);
        assertThat(event.orgId()).isEqualTo(3L);
        assertThat(event.operatorId()).isEqualTo(7L);
        assertThat(event.traceId()).isEqualTo("trace-1");
        assertThat(event.version()).isEqualTo(2);
        assertThat(event.occurredAt()).isEqualTo(now);

        ArgumentCaptor<MdOutbox> outbox = ArgumentCaptor.forClass(MdOutbox.class);
        verify(outboxMapper).insert(outbox.capture());
        assertThat(outbox.getValue().getId()).isEqualTo(1L);
        assertThat(outbox.getValue().getEventId()).isEqualTo("mdm-changed:10:100");
        assertThat(outbox.getValue().getEventType()).isEqualTo("MasterDataChangedEvent");
        assertThat(outbox.getValue().getAggregateType()).isEqualTo("MD_INSTANCE");
        assertThat(outbox.getValue().getAggregateId()).isEqualTo(10L);
        assertThat(outbox.getValue().getStatus()).isEqualTo("PENDING");
        assertThat(outbox.getValue().getAttempts()).isZero();
        assertThat(outbox.getValue().getOccurredAt()).isEqualTo(now);
        assertThat(outbox.getValue().getPayloadJson())
                .contains("\"typeCode\":\"material\",\"instanceId\":10");
        assertThat(outbox.getValue().getPayloadJson().indexOf("\"occurredAt\""))
                .isGreaterThan(outbox.getValue().getPayloadJson().indexOf("\"version\""));

        ArgumentCaptor<MdChangeFeed> feed = ArgumentCaptor.forClass(MdChangeFeed.class);
        verify(feedMapper).insert(feed.capture());
        assertThat(feed.getValue().getId()).isEqualTo(2L);
        assertThat(feed.getValue().getEventId()).isEqualTo("mdm-changed:10:100");
        assertThat(feed.getValue().getOperation()).isEqualTo("UPDATE");
        assertThat(feed.getValue().getCode()).isEqualTo("M001");
        assertThat(feed.getValue().getOrgId()).isEqualTo(3L);
    }

    @Test
    @DisplayName("合并事件携带 mergedIntoId 与合并后的版本")
    void mergedInstanceCarriesMergedIntoId() {
        MdInstance instance = instance(20L, "MERGED", 1);
        MdChangeLog log = new MdChangeLog();
        log.setId(101L);
        Map<String, Object> after = new LinkedHashMap<>();
        after.put("code", "M002");
        after.put("status", "MERGED");
        after.put("mergedIntoId", 10L);
        after.put("version", 1);

        MasterDataChangedEvent event = publisher.publishInstanceChange(log, instance, MdOperation.MERGE, after,
                7L, null, now);

        assertThat(event.mergedIntoId()).isEqualTo(10L);
        assertThat(event.version()).isEqualTo(1);
        ArgumentCaptor<MdOutbox> outbox = ArgumentCaptor.forClass(MdOutbox.class);
        verify(outboxMapper).insert(outbox.capture());
        assertThat(outbox.getValue().getPayloadJson()).contains("\"mergedIntoId\":10");
    }

    @Test
    @DisplayName("DRAFT、PENDING、FAILED 不发布事件")
    void nonEffectiveStatusesDoNotPublish() {
        MdInstance instance = instance(10L, "DRAFT", 0);
        MdChangeLog log = new MdChangeLog();
        log.setId(100L);
        for (String status : new String[] {"DRAFT", "PENDING", "FAILED"}) {
            Map<String, Object> after = new LinkedHashMap<>();
            after.put("status", status);
            assertThat(publisher.publishInstanceChange(log, instance, MdOperation.CREATE, after, 1L, 2L, now))
                    .isNull();
        }
        verifyNoInteractions(outboxMapper, feedMapper);
    }

    @Test
    @DisplayName("类型创建使用当前版本，仅写 outbox")
    void typeCreatedUsesCurrentVersion() {
        MdType type = type("material", 3);
        MasterDataTypeChangedEvent event = publisher.publishTypeChanged(type, MdTypeChangeType.TYPE_CREATED,
                7L, 3L, now);
        assertThat(event.eventId()).isEqualTo("mdm-type:material:3");
        ArgumentCaptor<MdOutbox> outbox = ArgumentCaptor.forClass(MdOutbox.class);
        verify(outboxMapper).insert(outbox.capture());
        assertThat(outbox.getValue().getEventType()).isEqualTo("MasterDataTypeChangedEvent");
        assertThat(outbox.getValue().getAggregateType()).isEqualTo("MD_TYPE");
        assertThat(outbox.getValue().getPayloadJson())
                .contains("\"typeCode\":\"material\",\"changeType\":\"TYPE_CREATED\"");
        assertThat(outbox.getValue().getPayloadJson().indexOf("\"occurredAt\""))
                .isGreaterThan(outbox.getValue().getPayloadJson().indexOf("\"operatorId\""));
        verifyNoInteractions(feedMapper);
        verify(typeMapper, never()).selectOne(any());
    }

    @Test
    @DisplayName("类型后续变更行锁递增版本并生成 mdm-type 事件")
    void laterTypeChangesBumpVersion() {
        MdType type = type("material", 3);
        when(typeMapper.selectOne(any())).thenReturn(type);
        when(typeMapper.update(isNull(), any(LambdaUpdateWrapper.class))).thenReturn(1);

        MasterDataTypeChangedEvent event = publisher.publishTypeChanged(type, MdTypeChangeType.ATTRIBUTE_CHANGED,
                7L, 3L, now);

        assertThat(event.eventId()).isEqualTo("mdm-type:material:4");
        assertThat(event.changeType()).isEqualTo(MdTypeChangeType.ATTRIBUTE_CHANGED);
        ArgumentCaptor<MdOutbox> outbox = ArgumentCaptor.forClass(MdOutbox.class);
        verify(outboxMapper).insert(outbox.capture());
        assertThat(outbox.getValue().getPayloadJson()).contains("\"changeType\":\"ATTRIBUTE_CHANGED\"");
        verify(typeMapper).update(isNull(), any(LambdaUpdateWrapper.class));
    }

    @Test
    @DisplayName("类型更新使用已持久化版本，不重复递增")
    void typeUpdatedUsesPersistedVersion() {
        MdType type = type("material", 1);
        when(typeMapper.selectOne(any())).thenReturn(type);

        MasterDataTypeChangedEvent event = publisher.publishTypeChanged(type, MdTypeChangeType.TYPE_UPDATED,
                7L, 3L, now);

        assertThat(event.eventId()).isEqualTo("mdm-type:material:1");
        verify(typeMapper, never()).update(isNull(), any(LambdaUpdateWrapper.class));
    }

    private MdInstance instance(long id, String status, int version) {
        MdInstance instance = new MdInstance();
        instance.setId(id);
        instance.setTypeId(5L);
        instance.setTypeCode("material");
        instance.setCode("M001");
        instance.setName("物料");
        instance.setStatus(status);
        instance.setVersion(version);
        return instance;
    }

    private MdType type(String code, int version) {
        MdType type = new MdType();
        type.setId(9L);
        type.setCode(code);
        type.setVersion(version);
        return type;
    }
}
