package com.eaio.iam.application.event;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

import java.time.Instant;
import java.util.List;

import com.baomidou.mybatisplus.core.MybatisConfiguration;
import com.baomidou.mybatisplus.core.metadata.TableInfoHelper;
import com.eaio.common.json.JsonUtils;
import com.eaio.iam.api.events.OrgLifecycleChangedEvent;
import com.eaio.iam.events.PermissionChangedEvent;
import com.eaio.iam.infrastructure.persistence.entity.EventOutbox;
import com.eaio.iam.infrastructure.persistence.mapper.EventOutboxMapper;
import org.apache.ibatis.builder.MapperBuilderAssistant;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.mockito.ArgumentCaptor;
import org.springframework.context.ApplicationEventPublisher;

class OutboxPublisherTest {

    @BeforeAll
    static void initTableInfo() {
        TableInfoHelper.initTableInfo(new MapperBuilderAssistant(new MybatisConfiguration(), ""), EventOutbox.class);
    }

    private EventOutboxMapper outboxMapper;
    private ApplicationEventPublisher eventPublisher;
    private OutboxPublisher publisher;

    @BeforeEach
    void setUp() {
        outboxMapper = mock(EventOutboxMapper.class);
        eventPublisher = mock(ApplicationEventPublisher.class);
        publisher = new OutboxPublisher(outboxMapper, eventPublisher);
    }

    @Test
    @DisplayName("组织生命周期事件：残缺 payload 反序列化后用 outbox 行补齐 eventId/occurredAt/operatorId")
    void lifecycleEventFillsMissingFieldsFromOutboxRow() {
        Instant occurredAt = Instant.parse("2026-12-30T08:00:00Z");
        EventOutbox row = row("evt-life-1", "OrgLifecycleChangedEvent", occurredAt, 7001L,
                "{\"nodeId\":1001,\"fromState\":\"ACTIVE\",\"toState\":\"DEREGISTERED\","
                        + "\"reason\":\"强制注销\",\"affectedUserCount\":3}");
        when(outboxMapper.selectList(any())).thenReturn(List.of(row));

        publisher.pollOnce();

        OrgLifecycleChangedEvent event = capture(OrgLifecycleChangedEvent.class);
        assertThat(event.eventId()).isEqualTo("evt-life-1");
        assertThat(event.occurredAt()).isEqualTo(occurredAt);
        assertThat(event.operatorId()).isEqualTo(7001L);
        assertThat(event.nodeId()).isEqualTo(1001L);
        assertThat(event.fromState()).isEqualTo("ACTIVE");
        assertThat(event.toState()).isEqualTo("DEREGISTERED");
        assertThat(event.reason()).isEqualTo("强制注销");
        assertThat(event.affectedUserCount()).isEqualTo(3);
        assertThat(event.handoverToOrgId()).isNull();
        verify(outboxMapper).update(any(), any());
    }

    @Test
    @DisplayName("组织生命周期事件：payload 自带完整字段时以 payload 为准，handoverToOrgId 可空可带值")
    void lifecycleEventKeepsCompletePayloadValues() {
        Instant occurredAt = Instant.parse("2026-12-30T09:00:00Z");
        OrgLifecycleChangedEvent payload = new OrgLifecycleChangedEvent("evt-payload-2", occurredAt, 1002L,
                "DEREGISTERED", "ARCHIVED", "归档清理", 0, 555L, 8002L);
        EventOutbox row = row("evt-row-2", "OrgLifecycleChangedEvent", Instant.parse("2026-12-30T08:00:00Z"),
                7001L, JsonUtils.toJson(payload));
        when(outboxMapper.selectList(any())).thenReturn(List.of(row));

        publisher.pollOnce();

        assertThat(capture(OrgLifecycleChangedEvent.class)).isEqualTo(payload);
    }

    @Test
    @DisplayName("PermissionChangedEvent 仍反序列化为类型化 record，行为不变")
    void permissionChangedEventStillTyped() {
        Instant occurredAt = Instant.parse("2026-12-30T08:05:00Z");
        PermissionChangedEvent payload = new PermissionChangedEvent("evt-perm-1", occurredAt, "ROLE", 9L,
                "GRANT", List.of(1L, 2L), 100L, 7001L);
        EventOutbox row = row("evt-perm-1", "PermissionChangedEvent", occurredAt, 7001L,
                JsonUtils.toJson(payload));
        when(outboxMapper.selectList(any())).thenReturn(List.of(row));

        publisher.pollOnce();

        PermissionChangedEvent event = capture(PermissionChangedEvent.class);
        assertThat(event.eventId()).isEqualTo("evt-perm-1");
        assertThat(event.subjectType()).isEqualTo("ROLE");
        assertThat(event.subjectId()).isEqualTo(9L);
        assertThat(event.affectedUserIds()).containsExactly(1L, 2L);
        assertThat(event.operatorId()).isEqualTo(7001L);
    }

    @Test
    @DisplayName("其他事件类型仍发布通用 OutboxEvent 封装，payload 原样保留")
    void otherEventTypesStillWrappedAsOutboxEvent() {
        Instant occurredAt = Instant.parse("2026-12-30T08:10:00Z");
        String payloadJson = "{\"nodeId\":1001,\"changeType\":\"CREATED\"}";
        EventOutbox row = row("evt-org-1", "OrgChangedEvent", occurredAt, 7001L, payloadJson);
        when(outboxMapper.selectList(any())).thenReturn(List.of(row));

        publisher.pollOnce();

        OutboxEvent event = capture(OutboxEvent.class);
        assertThat(event.eventId()).isEqualTo("evt-org-1");
        assertThat(event.eventType()).isEqualTo("OrgChangedEvent");
        assertThat(event.aggregateType()).isEqualTo("ORG");
        assertThat(event.aggregateId()).isEqualTo("1001");
        assertThat(event.payloadJson()).isEqualTo(payloadJson);
        assertThat(event.orgId()).isEqualTo(1001L);
        assertThat(event.operatorId()).isEqualTo(7001L);
        assertThat(event.occurredAt()).isEqualTo(occurredAt);
    }

    private <T> T capture(Class<T> type) {
        ArgumentCaptor<Object> captor = ArgumentCaptor.forClass(Object.class);
        verify(eventPublisher).publishEvent(captor.capture());
        return type.cast(captor.getValue());
    }

    private EventOutbox row(String eventId, String eventType, Instant occurredAt, Long operatorId,
                            String payloadJson) {
        EventOutbox row = new EventOutbox();
        row.setId(1L);
        row.setEventId(eventId);
        row.setEventType(eventType);
        row.setAggregateType("ORG");
        row.setAggregateId("1001");
        row.setPayloadJson(payloadJson);
        row.setOrgId(1001L);
        row.setOperatorId(operatorId);
        row.setStatus("PENDING");
        row.setRetryCount(0);
        row.setOccurredAt(occurredAt);
        return row;
    }
}
