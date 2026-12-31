package com.eaio.audit.application;

import com.eaio.audit.api.AuditNotifyPort;
import com.eaio.audit.config.AuditProperties;
import com.eaio.audit.infrastructure.persistence.entity.AlertEntity;
import com.eaio.iam.api.TenantCtxProvider;
import java.time.Instant;
import java.time.temporal.ChronoUnit;
import java.util.List;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.beans.factory.ObjectProvider;
import org.springframework.boot.autoconfigure.condition.ConditionalOnProperty;
import org.springframework.stereotype.Service;

@Service
@ConditionalOnProperty(name = "spring.datasource.url")
public class AuditAlertNotificationService {

    public static final String CATEGORY = "SECURITY";
    public static final String CHANNEL = "SITE";
    public static final String SKIPPED_REASON = "PORTAL_NOTIFY_UNAVAILABLE";

    private static final Logger log = LoggerFactory.getLogger(AuditAlertNotificationService.class);

    private final ObjectProvider<AuditNotifyPort> notifyPort;
    private final AuditProperties props;
    private final TenantCtxProvider tenantCtxProvider;

    public AuditAlertNotificationService(ObjectProvider<AuditNotifyPort> notifyPort, AuditProperties props,
            TenantCtxProvider tenantCtxProvider) {
        this.notifyPort = notifyPort;
        this.props = props;
        this.tenantCtxProvider = tenantCtxProvider;
    }

    public static AuditAlertNotificationService disabled() {
        return new AuditAlertNotificationService(null, null, null);
    }

    public void prepare(AlertEntity alert) {
        if (!CHANNEL.equals(alert.getNotifyChannel())) {
            return;
        }
        AuditNotifyPort port = port();
        if (port == null) {
            alert.setNotifyStatus("SKIPPED");
            alert.setNotifyError(SKIPPED_REASON);
            return;
        }
        try {
            port.send(CATEGORY, CHANNEL, "审计告警：" + alert.getRuleCode(), alert.getDetail(),
                    recipients(), "audit-alert:" + alert.getFingerprint());
            alert.setNotifyStatus("SENT");
            alert.setNotifyAttempts(1);
            alert.setNotifyError(null);
        } catch (RuntimeException ex) {
            alert.setNotifyStatus("FAILED");
            alert.setNotifyAttempts(1);
            alert.setNotifyError(truncate("审计告警推送失败：" + ex.getMessage()));
        }
    }

    public void notifyEscalation(AlertEntity alert, Instant now) {
        if (!CHANNEL.equals(alert.getNotifyChannel())) {
            return;
        }
        AuditNotifyPort port = port();
        if (port == null) {
            return;
        }
        String idempotencyKey = "audit-escalation:" + alert.getId() + ":"
                + now.truncatedTo(ChronoUnit.HOURS);
        try {
            port.send(CATEGORY, CHANNEL, "审计告警升级：" + alert.getRuleCode(), alert.getDetail(),
                    recipients(), idempotencyKey);
        } catch (RuntimeException ex) {
            log.warn("审计告警升级通知失败 alertId={}: {}", alert.getId(), ex.getMessage());
        }
    }

    private AuditNotifyPort port() {
        return notifyPort == null ? null : notifyPort.getIfAvailable();
    }

    private List<Long> recipients() {
        List<Long> configured = props.getAlert().getNotifyUserIds();
        if (configured != null && !configured.isEmpty()) {
            return configured;
        }
        return tenantCtxProvider.current().map(ctx -> List.of(ctx.userId())).orElseGet(() -> List.of(0L));
    }

    private static String truncate(String value) {
        return value.substring(0, Math.min(512, value.length()));
    }
}
