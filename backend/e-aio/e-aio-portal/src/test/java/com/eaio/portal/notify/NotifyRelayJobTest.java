package com.eaio.portal.notify;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyInt;
import static org.mockito.ArgumentMatchers.anyLong;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

import java.time.Duration;
import java.time.Instant;
import java.util.List;
import java.util.Map;

import com.eaio.audit.api.AuditApi;
import com.eaio.audit.api.dto.AuditEventCmd;
import com.eaio.portal.infrastructure.persistence.entity.NotifyTaskEntity;
import com.eaio.portal.infrastructure.persistence.mapper.NotifyTaskMapper;
import com.eaio.portal.support.PortalProperties;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.ArgumentCaptor;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;

@ExtendWith(MockitoExtension.class)
class NotifyRelayJobTest {

    @Mock
    private NotifyTaskMapper taskMapper;
    @Mock
    private AuditApi auditApi;
    @Mock
    private NotifyChannelSender sender;

    private PortalProperties properties;
    private NotifyRelayJob job;

    @BeforeEach
    void setUp() {
        properties = new PortalProperties();
        properties.getNotify().getEmail().setGatewayUrl("http://gateway.example/send");
        job = new NotifyRelayJob(taskMapper, properties, auditApi, Map.of("EMAIL", sender), null);
    }

    private NotifyTaskEntity task(String status, int attempts) {
        NotifyTaskEntity task = new NotifyTaskEntity();
        task.setId(7L);
        task.setChannel("EMAIL");
        task.setTitle("标题");
        task.setContent("正文内容");
        task.setReceiverAddress("alice@example.com");
        task.setStatus(status);
        task.setAttempts(attempts);
        task.setMaxAttempts(3);
        task.setIdempotencyKey("key-7");
        return task;
    }

    @Test
    void backoffScheduleIsOneFiveFifteenMinutes() {
        assertThat(NotifyRelayJob.nextRetryDelay(1)).isEqualTo(Duration.ofMinutes(1));
        assertThat(NotifyRelayJob.nextRetryDelay(2)).isEqualTo(Duration.ofMinutes(5));
        assertThat(NotifyRelayJob.nextRetryDelay(3)).isEqualTo(Duration.ofMinutes(15));
    }

    @Test
    void sentTaskIsMarkedSentWithTimestamp() {
        NotifyTaskEntity pending = task("PENDING", 0);
        when(taskMapper.selectDueTasks(any(), any(), eq(100))).thenReturn(List.of(pending));
        when(taskMapper.claim(eq(7L), eq("PENDING"), any())).thenReturn(1);
        when(taskMapper.selectById(7L)).thenReturn(task("SENDING", 0));
        when(sender.send(any())).thenReturn(SendResult.success());
        job.relayOnce();
        verify(taskMapper).markSent(eq(7L), any());
        verify(taskMapper, never()).markRetry(anyLong(), anyInt(), any(), any(), any());
    }

    @Test
    void failedSendRetriesWithBackoffThenMarksFailedAndAuditsWithoutBody() {
        NotifyTaskEntity pending = task("PENDING", 0);
        when(taskMapper.selectDueTasks(any(), any(), eq(100))).thenReturn(List.of(pending));
        when(taskMapper.claim(eq(7L), eq("PENDING"), any())).thenReturn(1);
        when(taskMapper.selectById(7L)).thenReturn(task("SENDING", 1));
        when(sender.send(any())).thenReturn(SendResult.failure(500, "HTTP_500"));
        job.relayOnce();
        ArgumentCaptor<Instant> retryAt = ArgumentCaptor.forClass(Instant.class);
        verify(taskMapper).markRetry(eq(7L), eq(2), retryAt.capture(), eq("HTTP_500"), any());
        assertThat(retryAt.getValue()).isAfter(Instant.now().plus(Duration.ofMinutes(4)));

        when(taskMapper.selectById(7L)).thenReturn(task("SENDING", 2));
        job.relayOnce();
        verify(taskMapper).markFailed(eq(7L), eq(3), eq("HTTP_500"), any());
        ArgumentCaptor<AuditEventCmd> audit = ArgumentCaptor.forClass(AuditEventCmd.class);
        verify(auditApi).record(audit.capture());
        assertThat(audit.getValue().afterValue().toString())
                .contains("FAILED", "HTTP_500")
                .doesNotContain("正文内容", "alice@example.com");
    }

    @Test
    void recoversStaleSendingTasksAndSkipsConditionalUpdateLosers() {
        NotifyTaskEntity stale = task("SENDING", 0);
        when(taskMapper.selectDueTasks(any(), any(), eq(100))).thenReturn(List.of(stale));
        when(taskMapper.claim(eq(7L), eq("SENDING"), any())).thenReturn(0);
        job.relayOnce();
        verify(sender, never()).send(any());

        when(taskMapper.claim(eq(7L), eq("SENDING"), any())).thenReturn(1);
        when(taskMapper.selectById(7L)).thenReturn(task("SENDING", 0));
        when(sender.send(any())).thenReturn(SendResult.success());
        job.relayOnce();
        verify(taskMapper).markSent(eq(7L), any());
    }

    @Test
    void disabledOrUnconfiguredChannelIsSkippedWithoutRetry() {
        properties.getNotify().getEmail().setGatewayUrl(null);
        NotifyTaskEntity pending = task("PENDING", 0);
        when(taskMapper.selectDueTasks(any(), any(), eq(100))).thenReturn(List.of(pending));
        when(taskMapper.claim(eq(7L), eq("PENDING"), any())).thenReturn(1);
        when(taskMapper.selectById(7L)).thenReturn(task("SENDING", 0));
        job.relayOnce();
        verify(taskMapper).markSkipped(eq(7L), eq("CHANNEL_NOT_CONFIGURED"), any());
        verify(sender, never()).send(any());
        verify(taskMapper, never()).markRetry(anyLong(), anyInt(), any(), any(), any());
        verify(auditApi).record(any(AuditEventCmd.class));
    }
}
