package com.eaio.mdm.application.event;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.doThrow;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

import java.time.Instant;
import java.util.List;
import java.util.Locale;
import java.util.concurrent.atomic.AtomicReference;

import com.baomidou.mybatisplus.core.MybatisConfiguration;
import com.baomidou.mybatisplus.core.conditions.query.LambdaQueryWrapper;
import com.baomidou.mybatisplus.core.metadata.TableInfoHelper;
import com.eaio.common.json.JsonUtils;
import com.eaio.mdm.api.MdOperation;
import com.eaio.mdm.api.events.MasterDataChangedEvent;
import com.eaio.mdm.domain.event.MdOutbox;
import com.eaio.mdm.infrastructure.persistence.mapper.MdOutboxMapper;
import org.apache.ibatis.builder.MapperBuilderAssistant;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.mockito.ArgumentCaptor;
import org.springframework.context.ApplicationEventPublisher;

class OutboxRelayTest {

    @BeforeAll
    static void initTableInfo() {
        TableInfoHelper.initTableInfo(new MapperBuilderAssistant(new MybatisConfiguration(), ""), MdOutbox.class);
    }

    private MdOutboxMapper mapper;
    private ApplicationEventPublisher eventPublisher;
    private OutboxRelay relay;

    @BeforeEach
    void setUp() {
        mapper = mock(MdOutboxMapper.class);
        eventPublisher = mock(ApplicationEventPublisher.class);
        relay = new OutboxRelay(mapper, eventPublisher, 6);
    }

    @Test
    @DisplayName("中继按 id 升序锁 100 条并投递成功标记 DELIVERED")
    void deliversPendingRowsInOrder() {
        MdOutbox row = pending(1L, "PENDING", 0);
        AtomicReference<LambdaQueryWrapper<MdOutbox>> query = new AtomicReference<>();
        when(mapper.selectList(any())).thenAnswer(invocation -> {
            query.set(invocation.getArgument(0));
            return List.of(row);
        });

        int delivered = relay.pollOnce();

        assertThat(delivered).isEqualTo(1);
        String sql = query.get().getSqlSegment().replaceAll("\\s+", " ").trim().toLowerCase(Locale.ROOT);
        assertThat(sql).contains("status in");
        assertThat(sql).contains("next_retry_at");
        assertThat(sql).contains("order by id asc");
        assertThat(sql).contains("limit 100 for update skip locked");
        ArgumentCaptor<Object> event = ArgumentCaptor.forClass(Object.class);
        verify(eventPublisher).publishEvent(event.capture());
        assertThat(event.getValue()).isInstanceOf(MasterDataChangedEvent.class);
        assertThat(((MasterDataChangedEvent) event.getValue()).eventId()).isEqualTo("mdm-changed:1:10");
        assertThat(row.getStatus()).isEqualTo("DELIVERED");
        assertThat(row.getDeliveredAt()).isNotNull();
        assertThat(row.getNextRetryAt()).isNull();
        verify(mapper).updateById(row);
    }

    @Test
    @DisplayName("首次失败回退 1 分钟并截断错误到 1000 字符")
    void firstFailureSchedulesOneMinuteBackoff() {
        MdOutbox row = pending(2L, "PENDING", 0);
        when(mapper.selectList(any())).thenReturn(List.of(row));
        doThrow(new IllegalStateException("x".repeat(1200))).when(eventPublisher).publishEvent(any(Object.class));
        Instant before = Instant.now();

        int delivered = relay.pollOnce();

        Instant after = Instant.now();
        assertThat(delivered).isZero();
        assertThat(row.getStatus()).isEqualTo("FAILED");
        assertThat(row.getAttempts()).isEqualTo(1);
        assertThat(row.getLastError()).hasSize(1000);
        assertThat(row.getNextRetryAt()).isBetween(before.plusSeconds(60), after.plusSeconds(60));
        verify(mapper).updateById(row);
    }

    @Test
    @DisplayName("第六次失败置 DEAD 并清空下次重试时间")
    void sixthFailureMarksDead() {
        MdOutbox row = pending(3L, "FAILED", 5);
        when(mapper.selectList(any())).thenReturn(List.of(row));
        doThrow(new IllegalStateException("boom")).when(eventPublisher).publishEvent(any(Object.class));

        relay.pollOnce();

        assertThat(row.getStatus()).isEqualTo("DEAD");
        assertThat(row.getAttempts()).isEqualTo(6);
        assertThat(row.getNextRetryAt()).isNull();
    }

    private MdOutbox pending(long id, String status, int attempts) {
        MasterDataChangedEvent event = new MasterDataChangedEvent("mdm-changed:1:10", "material", 1L, "M001",
                MdOperation.UPDATE, 2L, null, 7L, "trace-1", 1, Instant.now());
        MdOutbox row = new MdOutbox();
        row.setId(id);
        row.setEventId("mdm-changed:1:10");
        row.setEventType("MasterDataChangedEvent");
        row.setAggregateType("MD_INSTANCE");
        row.setAggregateId(1L);
        row.setPayloadJson(JsonUtils.toJson(event));
        row.setStatus(status);
        row.setAttempts(attempts);
        row.setOccurredAt(Instant.now());
        return row;
    }
}
