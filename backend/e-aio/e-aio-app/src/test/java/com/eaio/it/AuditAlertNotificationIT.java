package com.eaio.it;

import static org.assertj.core.api.Assertions.assertThat;

import com.eaio.audit.api.AuditAction;
import com.eaio.audit.api.AuditApi;
import com.eaio.audit.api.AuditChainApi;
import com.eaio.audit.api.AuditResult;
import com.eaio.audit.api.AuditSource;
import com.eaio.audit.api.dto.AuditEventCmd;
import com.eaio.audit.api.dto.ChainVerifyCmd;
import com.eaio.audit.application.AuditAlertEscalationService;
import com.eaio.audit.application.AuditJobSettings;
import com.eaio.audit.config.AuditProperties;
import java.time.Instant;
import java.util.UUID;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.jdbc.core.JdbcTemplate;

@SpringBootTest(webEnvironment = SpringBootTest.WebEnvironment.RANDOM_PORT)
class AuditAlertNotificationIT extends IntegrationTestBase {

    @Autowired
    private AuditApi auditApi;
    @Autowired
    private AuditChainApi chainApi;
    @Autowired
    private AuditAlertEscalationService escalationService;
    @Autowired
    private AuditProperties props;
    @Autowired
    private AuditJobSettings jobSettings;
    @Autowired
    private JdbcTemplate jdbc;

    @Test
    void alertWithoutPortalStaysSkippedAndEscalationDoesNotFakeDelivery() {
        assertThat(props.getRetention().getLoginLogDays()).isEqualTo(180);
        assertThat(jobSettings.loginLogRetentionDays()).isEqualTo(180);

        String chainKey = "IT-ALERT-" + UUID.randomUUID();
        UUID uid = UUID.randomUUID();
        auditApi.record(new AuditEventCmd(uid, chainKey, Instant.now(), 0L, "it", 0L, "it", AuditAction.CREATE,
                "IT_ALERT", String.valueOf(uid), "alert-it", null, null, AuditResult.SUCCESS, null,
                null, null, null, null, null, null, AuditSource.SYNC));
        assertThat(chainApi.verify(new ChainVerifyCmd(chainKey, 0, 0, true)).verified()).isTrue();

        jdbc.execute("ALTER TABLE eaio_audit.audit_event DISABLE TRIGGER ALL");
        jdbc.execute("DO $$ DECLARE p text; BEGIN FOR p IN "
                + "SELECT inhrelid::regclass::text FROM pg_inherits "
                + "WHERE inhparent = 'eaio_audit.audit_event'::regclass LOOP "
                + "EXECUTE 'ALTER TABLE ' || p || ' DISABLE TRIGGER ALL'; "
                + "END LOOP; END $$");
        try {
            jdbc.update("UPDATE eaio_audit.audit_event SET summary = 'tampered' WHERE event_uid = ?", uid);
        } finally {
            jdbc.execute("ALTER TABLE eaio_audit.audit_event ENABLE TRIGGER ALL");
            jdbc.execute("DO $$ DECLARE p text; BEGIN FOR p IN "
                    + "SELECT inhrelid::regclass::text FROM pg_inherits "
                    + "WHERE inhparent = 'eaio_audit.audit_event'::regclass LOOP "
                    + "EXECUTE 'ALTER TABLE ' || p || ' ENABLE TRIGGER ALL'; "
                    + "END LOOP; END $$");
        }

        assertThat(chainApi.verify(new ChainVerifyCmd(chainKey, 0, 0, true)).verified()).isFalse();

        Long alertId = jdbc.queryForObject(
                "SELECT id FROM eaio_audit.audit_alert WHERE rule_code = 'CHAIN_BROKEN' AND subject_key = ?",
                Long.class, chainKey);
        assertThat(alertId).isNotNull();
        assertThat(jdbc.queryForObject("SELECT notify_channel FROM eaio_audit.audit_alert WHERE id = ?",
                String.class, alertId)).isEqualTo("SITE");
        assertThat(jdbc.queryForObject("SELECT notify_status FROM eaio_audit.audit_alert WHERE id = ?",
                String.class, alertId)).isEqualTo("SKIPPED");
        assertThat(jdbc.queryForObject("SELECT notify_error FROM eaio_audit.audit_alert WHERE id = ?",
                String.class, alertId)).isEqualTo("PORTAL_NOTIFY_UNAVAILABLE");

        jdbc.update("UPDATE eaio_audit.audit_alert SET created_at = ? WHERE id = ?",
                java.sql.Timestamp.from(Instant.now().minusSeconds(3600)), alertId);
        assertThat(escalationService.escalate(Instant.now(), 1)).isGreaterThanOrEqualTo(1);
        assertThat(jdbc.queryForObject("SELECT ack_status FROM eaio_audit.audit_alert WHERE id = ?",
                String.class, alertId)).isEqualTo("ESCALATED");
        assertThat(jdbc.queryForObject("SELECT notify_status FROM eaio_audit.audit_alert WHERE id = ?",
                String.class, alertId)).isEqualTo("SKIPPED");
    }
}
