package com.eaio.portal.notify;

import java.time.Duration;
import java.time.Instant;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.UUID;

import com.eaio.audit.api.AuditAction;
import com.eaio.audit.api.AuditApi;
import com.eaio.audit.api.AuditResult;
import com.eaio.audit.api.AuditSource;
import com.eaio.audit.api.dto.AuditEventCmd;
import com.eaio.portal.infrastructure.persistence.entity.NotifyTaskEntity;
import com.eaio.portal.infrastructure.persistence.mapper.NotifyTaskMapper;
import com.eaio.portal.support.PortalProperties;
import com.eaio.portal.support.PortalSchedulerLocker;
import org.springframework.boot.autoconfigure.condition.ConditionalOnProperty;
import org.springframework.scheduling.annotation.Scheduled;
import org.springframework.stereotype.Component;

@Component
@ConditionalOnProperty(name = "spring.datasource.url")
public class NotifyRelayJob {

    private static final int BATCH_LIMIT = 100;
    private static final Duration STALE_AFTER = Duration.ofMinutes(5);
    private static final Duration LOCK_FOR = Duration.ofSeconds(60);

    private final NotifyTaskMapper taskMapper;
    private final PortalProperties properties;
    private final AuditApi auditApi;
    private final Map<String, NotifyChannelSender> senders;
    private final PortalSchedulerLocker locker;

    public NotifyRelayJob(NotifyTaskMapper taskMapper,
                          PortalProperties properties,
                          AuditApi auditApi,
                          Map<String, NotifyChannelSender> senders,
                          PortalSchedulerLocker locker) {
        this.taskMapper = taskMapper;
        this.properties = properties;
        this.auditApi = auditApi;
        Map<String, NotifyChannelSender> normalized = new HashMap<>(senders);
        senders.values().forEach(sender -> {
            String channel = sender.channel();
            if (channel != null) {
                normalized.putIfAbsent(channel, sender);
            }
        });
        this.senders = normalized;
        this.locker = locker;
    }

    @Scheduled(fixedDelayString = "30000")
    public void relay() {
        if (locker == null) {
            relayOnce();
            return;
        }
        locker.tryLock("portal:notify:relay", LOCK_FOR).ifPresent(handle -> {
            try {
                relayOnce();
            } finally {
                handle.release();
            }
        });
    }

    public void relayOnce() {
        Instant now = Instant.now();
        List<NotifyTaskEntity> due = taskMapper.selectDueTasks(now, now.minus(STALE_AFTER), BATCH_LIMIT);
        if (due == null || due.isEmpty()) {
            return;
        }
        int maxAttempts = Math.max(1, properties.getNotify().getMaxAttempts());
        for (NotifyTaskEntity candidate : due) {
            if (taskMapper.claim(candidate.getId(), candidate.getStatus(), now) != 1) {
                continue;
            }
            NotifyTaskEntity task = taskMapper.selectById(candidate.getId());
            if (task == null || !"SENDING".equals(task.getStatus())) {
                continue;
            }
            process(task, now, maxAttempts);
        }
    }

    private void process(NotifyTaskEntity task, Instant now, int maxAttempts) {
        String channel = task.getChannel();
        NotifyChannelSender sender = senders.get(channel);
        PortalProperties.Notify config = properties.getNotify();
        if (!config.enabled(channel) || sender == null || config.urlFor(channel) == null
                || task.getReceiverAddress() == null || task.getReceiverAddress().isBlank()) {
            String error = config.urlFor(channel) == null ? "CHANNEL_NOT_CONFIGURED" : "NO_ADDRESS";
            if (!config.enabled(channel)) {
                error = "CHANNEL_NOT_CONFIGURED";
            }
            taskMapper.markSkipped(task.getId(), error, now);
            recordAudit(task, error, "SKIPPED", task.getAttempts());
            return;
        }
        SendResult result = sender.send(task);
        if (result.ok()) {
            taskMapper.markSent(task.getId(), now);
            return;
        }
        int attempts = (task.getAttempts() == null ? 0 : task.getAttempts()) + 1;
        String error = truncate(result.errorMessage() == null ? "SEND_FAILED" : result.errorMessage());
        if (attempts >= maxAttempts) {
            taskMapper.markFailed(task.getId(), attempts, error, now);
            recordAudit(task, error, "FAILED", attempts);
        } else {
            taskMapper.markRetry(task.getId(), attempts, now.plus(nextRetryDelay(attempts)), error, now);
        }
    }

    public static Duration nextRetryDelay(int attempts) {
        return switch (attempts) {
            case 1 -> Duration.ofMinutes(1);
            case 2 -> Duration.ofMinutes(5);
            default -> Duration.ofMinutes(15);
        };
    }

    private void recordAudit(NotifyTaskEntity task, String error, String status, Integer attempts) {
        Map<String, Object> details = new HashMap<>();
        details.put("taskId", task.getId());
        details.put("channel", task.getChannel());
        details.put("attempts", attempts);
        details.put("status", status);
        details.put("lastError", error);
        auditApi.record(new AuditEventCmd(UUID.randomUUID(), "portal_notify:" + task.getId(),
                Instant.now(), task.getReceiverUserId(), null, null, "portal", AuditAction.UPDATE,
                "PORTAL_NOTIFY_TASK", String.valueOf(task.getId()),
                "通知任务" + status, null, details, AuditResult.FAILURE, null,
                null, null, null, null, null, null, AuditSource.ASYNC));
    }

    private static String truncate(String value) {
        return value.length() > 512 ? value.substring(0, 512) : value;
    }
}
