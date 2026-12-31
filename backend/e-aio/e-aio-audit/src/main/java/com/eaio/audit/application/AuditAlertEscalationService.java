package com.eaio.audit.application;

import com.eaio.audit.infrastructure.persistence.entity.AlertEntity;
import com.eaio.audit.infrastructure.persistence.mapper.AuditAlertMapper;
import java.time.Duration;
import java.time.Instant;
import java.util.List;
import org.springframework.boot.autoconfigure.condition.ConditionalOnProperty;
import org.springframework.stereotype.Service;

@Service
@ConditionalOnProperty(name = "spring.datasource.url")
public class AuditAlertEscalationService {

    public static final int BATCH_SIZE = 200;

    private final AuditAlertMapper alertMapper;
    private final AuditAlertNotificationService notificationService;

    public AuditAlertEscalationService(AuditAlertMapper alertMapper,
            AuditAlertNotificationService notificationService) {
        this.alertMapper = alertMapper;
        this.notificationService = notificationService;
    }

    public int escalate(Instant now, int afterMinutes) {
        Instant cutoff = now.minus(Duration.ofMinutes(Math.max(1, afterMinutes)));
        List<AlertEntity> candidates = alertMapper.selectOpenForEscalation(cutoff, BATCH_SIZE);
        int escalated = 0;
        for (AlertEntity alert : candidates) {
            if (!shouldEscalate(alert, now, afterMinutes)) {
                continue;
            }
            if (alertMapper.escalate(alert.getId(), now) > 0) {
                escalated++;
                notificationService.notifyEscalation(alert, now);
            }
        }
        return escalated;
    }

    public static boolean shouldEscalate(AlertEntity alert, Instant now, int afterMinutes) {
        if (alert == null || alert.getCreatedAt() == null || !"OPEN".equals(alert.getAckStatus())) {
            return false;
        }
        Instant deadline = now.minus(Duration.ofMinutes(Math.max(1, afterMinutes)));
        return !alert.getCreatedAt().isAfter(deadline);
    }
}
