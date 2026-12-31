package com.eaio.it;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import com.eaio.audit.api.AuditAction;
import com.eaio.audit.api.AuditApi;
import com.eaio.audit.api.AuditResult;
import com.eaio.audit.api.AuditSource;
import com.eaio.audit.api.LoginType;
import com.eaio.audit.api.dto.AuditEventCmd;
import com.eaio.audit.api.dto.LoginAuditCmd;
import com.eaio.audit.application.ChainFreezeRegistry;
import java.sql.Connection;
import java.sql.SQLException;
import java.sql.Statement;
import java.time.Instant;
import java.util.UUID;
import javax.sql.DataSource;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.jdbc.datasource.DataSourceUtils;
import org.springframework.transaction.support.TransactionTemplate;

@SpringBootTest(webEnvironment = SpringBootTest.WebEnvironment.RANDOM_PORT)
class AuditWormIT extends IntegrationTestBase {

    private static final String WORM_STATE = "P0001";
    private static final String INSUFFICIENT_PRIVILEGE = "42501";

    @Autowired
    private AuditApi auditApi;
    @Autowired
    private ChainFreezeRegistry freezeRegistry;
    @Autowired
    private JdbcTemplate jdbc;
    @Autowired
    private DataSource dataSource;
    @Autowired
    private TransactionTemplate transactionTemplate;

    @Test
    void updateAndDeleteOnFlowTablesAreRejected() {
        String chainKey = "IT-WORM-" + UUID.randomUUID();
        UUID uid = UUID.randomUUID();
        auditApi.record(event(uid, chainKey, Instant.now()));
        auditApi.recordLogin(login(UUID.randomUUID(), "IT-LOGIN-" + UUID.randomUUID(), Instant.now()));

        assertThatThrownBy(() -> jdbc.update("UPDATE eaio_audit.audit_event SET summary = 'tamper' WHERE event_uid = ?",
                uid)).isInstanceOf(Exception.class)
                .satisfies(ex -> assertThat(sqlState(ex)).isEqualTo(WORM_STATE));

        assertThatThrownBy(() -> jdbc.update("DELETE FROM eaio_audit.audit_login_log WHERE username = 'it-worm-user'"))
                .isInstanceOf(Exception.class)
                .satisfies(ex -> assertThat(sqlState(ex)).isEqualTo(WORM_STATE));

        long remaining = jdbc.queryForObject(
                "SELECT count(*) FROM eaio_audit.audit_event WHERE event_uid = ?", Long.class, uid);
        assertThat(remaining).isEqualTo(1L);
        assertThat(freezeRegistry.isFrozen(chainKey)).isFalse();
    }

    @Test
    void zeroRowUpdateIsRejectedWithoutFreezingChain() {
        String chainKey = "IT-WORM-ZERO-" + UUID.randomUUID();
        UUID uid = UUID.randomUUID();
        auditApi.record(event(uid, chainKey, Instant.now()));

        assertThatThrownBy(() -> jdbc.update(
                "UPDATE eaio_audit.audit_event SET summary = 'zero-row' WHERE event_uid = ?",
                UUID.randomUUID())).isInstanceOf(Exception.class)
                .satisfies(ex -> assertThat(sqlState(ex)).isEqualTo(WORM_STATE));

        assertThat(freezeRegistry.isFrozen(chainKey)).isFalse();
        assertThat(jdbc.queryForObject(
                "SELECT count(*) FROM eaio_audit.audit_query_preset WHERE preset_code = ?",
                Long.class, ChainFreezeRegistry.FREEZE_PREFIX + chainKey)).isZero();
    }

    @Test
    void futurePartitionInheritsWormGuard() {
        String partition = "audit_event_p209901";
        String chainKey = "IT-WORM-PART-" + UUID.randomUUID();
        UUID uid = UUID.randomUUID();
        Instant occurredAt = Instant.parse("2099-01-15T10:00:00Z");
        jdbc.execute("CREATE TABLE eaio_audit." + partition
                + " PARTITION OF eaio_audit.audit_event "
                + "FOR VALUES FROM ('2099-01-01 00:00:00+00') TO ('2099-02-01 00:00:00+00')");
        try {
            auditApi.record(event(uid, chainKey, occurredAt));
            assertThat(jdbc.queryForObject("SELECT count(*) FROM eaio_audit." + partition
                    + " WHERE event_uid = ?", Long.class, uid)).isEqualTo(1L);

            assertThatThrownBy(() -> jdbc.update("UPDATE eaio_audit." + partition
                    + " SET summary = 'tamper' WHERE event_uid = ?", uid))
                    .isInstanceOf(Exception.class)
                    .satisfies(ex -> assertThat(sqlState(ex)).isEqualTo(WORM_STATE));
            assertThatThrownBy(() -> jdbc.update("DELETE FROM eaio_audit." + partition
                    + " WHERE event_uid = ?", uid))
                    .isInstanceOf(Exception.class)
                    .satisfies(ex -> assertThat(sqlState(ex)).isEqualTo(WORM_STATE));
        } finally {
            jdbc.execute("DROP TABLE IF EXISTS eaio_audit." + partition);
        }
    }

    @Test
    void truncateIsRejectedByRevokedRolePrivileges() {
        for (String table : new String[] {"audit_event", "audit_login_log", "audit_perm_change",
                "audit_fin_trail", "audit_chain_root"}) {
            assertThat(jdbc.queryForObject(
                    "SELECT has_table_privilege('eaio_app', 'eaio_audit." + table + "', 'UPDATE')",
                    Boolean.class)).as("eaio_app UPDATE %s", table).isFalse();
            assertThat(jdbc.queryForObject(
                    "SELECT has_table_privilege('eaio_app', 'eaio_audit." + table + "', 'TRUNCATE')",
                    Boolean.class)).as("eaio_app TRUNCATE %s", table).isFalse();
            assertThat(jdbc.queryForObject(
                    "SELECT has_table_privilege('eaio_app', 'eaio_audit." + table + "', 'SELECT')",
                    Boolean.class)).as("eaio_app SELECT %s", table).isTrue();
            assertThat(jdbc.queryForObject(
                    "SELECT has_table_privilege('eaio_app', 'eaio_audit." + table + "', 'INSERT')",
                    Boolean.class)).as("eaio_app INSERT %s", table).isTrue();
        }

        assertThat(jdbc.queryForObject(
                "SELECT has_table_privilege('eaio_app', 'eaio_audit.audit_alert', 'UPDATE')",
                Boolean.class)).isFalse();
        assertThat(jdbc.queryForObject(
                "SELECT has_column_privilege('eaio_app', 'eaio_audit.audit_alert', 'ack_status', 'UPDATE')",
                Boolean.class)).isTrue();
        assertThat(jdbc.queryForObject(
                "SELECT has_column_privilege('eaio_app', 'eaio_audit.audit_alert', 'notify_status', 'UPDATE')",
                Boolean.class)).isFalse();

        transactionTemplate.executeWithoutResult(status -> {
            Connection connection = DataSourceUtils.getConnection(dataSource);
            try (Statement statement = connection.createStatement()) {
                statement.execute("SET LOCAL ROLE eaio_app");
                assertThatThrownBy(() -> statement.execute("TRUNCATE eaio_audit.audit_event"))
                        .isInstanceOf(SQLException.class)
                        .satisfies(ex -> assertThat(sqlState(ex)).isEqualTo(INSUFFICIENT_PRIVILEGE));
            } catch (SQLException ex) {
                throw new IllegalStateException(ex);
            } finally {
                DataSourceUtils.releaseConnection(connection, dataSource);
            }
        });
    }

    private static AuditEventCmd event(UUID uid, String chainKey, Instant occurredAt) {
        return new AuditEventCmd(uid, chainKey, occurredAt, 0L, "it", 0L, "it", AuditAction.CREATE,
                "IT_WORM", String.valueOf(uid), "worm-it", null, null, AuditResult.SUCCESS, null,
                null, null, null, null, null, null, AuditSource.SYNC);
    }

    private static LoginAuditCmd login(UUID uid, String chainKey, Instant occurredAt) {
        return new LoginAuditCmd(uid, chainKey, occurredAt, "it-worm-user", 0L, LoginType.PASSWORD,
                AuditResult.SUCCESS, null, "127.0.0.1", "it", "it-session", null, "it-trace");
    }

    private static String sqlState(Throwable ex) {
        for (Throwable current = ex; current != null; current = current.getCause()) {
            if (current instanceof SQLException sql) {
                return sql.getSQLState();
            }
        }
        return null;
    }
}
