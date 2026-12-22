package com.eaio.approval.application.outbox;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.doAnswer;
import static org.mockito.Mockito.doThrow;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

import java.time.Instant;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Optional;
import java.util.concurrent.atomic.AtomicReference;

import com.baomidou.mybatisplus.core.MybatisConfiguration;
import com.baomidou.mybatisplus.core.conditions.query.LambdaQueryWrapper;
import com.baomidou.mybatisplus.core.conditions.update.LambdaUpdateWrapper;
import com.baomidou.mybatisplus.core.metadata.TableInfoHelper;
import com.eaio.approval.domain.outbox.ApprovalOutboxEvent;
import com.eaio.approval.infrastructure.persistence.mapper.ApprovalOutboxEventMapper;
import org.apache.ibatis.builder.MapperBuilderAssistant;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.springframework.context.ApplicationEventPublisher;

class ApprovalOutboxPublisherTest {

    @BeforeAll
    static void initTableInfo() {
        TableInfoHelper.initTableInfo(new MapperBuilderAssistant(new MybatisConfiguration(), ""),
                ApprovalOutboxEvent.class);
    }

    private final ApprovalOutboxEventMapper mapper = mock(ApprovalOutboxEventMapper.class);
    private final ApplicationEventPublisher eventPublisher = mock(ApplicationEventPublisher.class);
    private final ApprovalOutboxLocker locker = mock(ApprovalOutboxLocker.class);
    private final ApprovalOutboxPublisher publisher = new ApprovalOutboxPublisher(mapper, eventPublisher, locker);

    @BeforeEach
    void setUpLocker() {
        ApprovalOutboxLocker.LockHandle handle = mock(ApprovalOutboxLocker.LockHandle.class);
        when(locker.tryLock()).thenReturn(Optional.of(handle));
    }

    @Test
    @DisplayName("轮询查询按 occurred_at,id 升序并 LIMIT 100")
    void pollOnceOrdersByOccurredAtAndIdWithLimit100() {
        AtomicReference<LambdaQueryWrapper<ApprovalOutboxEvent>> captured = new AtomicReference<>();
        doAnswer(invocation -> {
            captured.set(invocation.getArgument(0));
            return List.of();
        }).when(mapper).selectList(any());
        publisher.pollOnce();
        String sql = captured.get().getSqlSegment().replaceAll("\\s+", " ").trim().toLowerCase(Locale.ROOT);
        assertThat(sql).contains("order by occurred_at asc");
        assertThat(sql).contains("id asc");
        assertThat(sql.indexOf("occurred_at asc")).isLessThan(sql.indexOf("id asc"));
        assertThat(sql).contains("limit 100 for update skip locked");
    }

    @Test
    @DisplayName("前四次失败按 30s/2m/10m/1h 退避，第五次置 DEAD")
    void failureBackoffAndDeadBoundary() {
        doThrow(new IllegalStateException("boom")).when(eventPublisher).publishEvent(any(Object.class));
        int[] expectedSeconds = {30, 120, 600, 3600};
        for (int retry = 1; retry <= 5; retry++) {
            ApprovalOutboxEvent row = event("{}");
            row.setRetryCount(retry - 1);
            when(mapper.selectList(any())).thenReturn(List.of(row));
            AtomicReference<LambdaUpdateWrapper<ApprovalOutboxEvent>> update = new AtomicReference<>();
            doAnswer(invocation -> {
                update.set(invocation.getArgument(1));
                return 1;
            }).when(mapper).update(any(), any());
            Instant before = Instant.now();
            publisher.pollOnce();
            Instant after = Instant.now();
            LambdaUpdateWrapper<ApprovalOutboxEvent> wrapper = update.get();
            assertThat(wrapper).isNotNull();
            Map<String, Object> params = wrapper.getParamNameValuePairs();
            assertThat(params.values()).contains(retry);
            if (retry < 5) {
                Instant scheduled = params.values().stream()
                        .filter(Instant.class::isInstance)
                        .map(Instant.class::cast)
                        .findFirst()
                        .orElseThrow();
                assertThat(scheduled).isBetween(before.plusSeconds(expectedSeconds[retry - 1]),
                        after.plusSeconds(expectedSeconds[retry - 1]));
                assertThat(wrapper.getSqlSet().toLowerCase(Locale.ROOT)).contains("next_retry_at");
                assertThat(wrapper.getSqlSet().toLowerCase(Locale.ROOT)).doesNotContain("status");
            } else {
                assertThat(wrapper.getSqlSet().toLowerCase(Locale.ROOT)).contains("status");
                assertThat(params.values()).contains("DEAD");
            }
        }
    }

    @Test
    @DisplayName("拿不到发布锁时跳过轮询并释放已获取的锁")
    void scheduledPollRespectsLock() {
        when(locker.tryLock()).thenReturn(Optional.empty());
        publisher.scheduledPoll();
        verify(mapper, never()).selectList(any());

        ApprovalOutboxLocker.LockHandle handle = mock(ApprovalOutboxLocker.LockHandle.class);
        when(locker.tryLock()).thenReturn(Optional.of(handle));
        when(mapper.selectList(any())).thenReturn(List.of());
        publisher.scheduledPoll();
        verify(mapper).selectList(any());
        verify(handle).release();
    }

    private static ApprovalOutboxEvent event(String payloadJson) {
        ApprovalOutboxEvent row = new ApprovalOutboxEvent();
        row.setId(1L);
        row.setEventId("evt-1");
        row.setEventType("ApprovalCompletedEvent");
        row.setPayloadJson(payloadJson);
        row.setStatus("PENDING");
        row.setOccurredAt(Instant.now());
        return row;
    }
}
