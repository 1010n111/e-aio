package com.eaio.it;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatCode;

import com.eaio.platform.api.dto.AuditRecord;
import com.eaio.platform.api.port.AuditPort;
import com.eaio.platform.application.file.AuditFallbackRecorder;
import java.util.UUID;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.jdbc.core.JdbcTemplate;

@SpringBootTest(webEnvironment = SpringBootTest.WebEnvironment.RANDOM_PORT)
class AuditPortFallbackIT extends IntegrationTestBase {

    @Autowired
    private AuditFallbackRecorder recorder;
    @Autowired(required = false)
    private AuditPort auditPort;
    @Autowired
    private JdbcTemplate jdbc;

    @Test
    void adapterWritesAuditEventAndFallbackBranchesAreCountedWithoutRollback() {
        assertThat(auditPort).as("PlatformAuditPortAdapter 已装配").isNotNull();

        String adapterResource = "it-adapter-" + UUID.randomUUID();
        recorder.record(auditPort, record(adapterResource));
        assertThat(jdbc.queryForObject(
                "SELECT count(*) FROM eaio_audit.audit_event WHERE module = 'platform' AND summary = ?",
                Long.class, "UPLOAD " + adapterResource)).isEqualTo(1L);

        long fallbackBefore = recorder.fallbackCount();
        String fallbackResource = "it-fallback-" + UUID.randomUUID();
        recorder.record(null, record(fallbackResource));
        assertThat(recorder.fallbackCount()).isEqualTo(fallbackBefore + 1);
        assertThat(jdbc.queryForObject(
                "SELECT count(*) FROM eaio_audit.audit_event WHERE summary = ?",
                Long.class, "UPLOAD " + fallbackResource)).isZero();

        long failureBefore = recorder.failureCount();
        String failingResource = "it-failing-" + UUID.randomUUID();
        AuditPort failing = ignored -> {
            throw new IllegalStateException("audit port unavailable");
        };
        assertThatCode(() -> recorder.record(failing, record(failingResource))).doesNotThrowAnyException();
        assertThat(recorder.failureCount()).isEqualTo(failureBefore + 1);
        assertThat(jdbc.queryForObject(
                "SELECT count(*) FROM eaio_audit.audit_event WHERE summary = ?",
                Long.class, "UPLOAD " + failingResource)).isZero();
    }

    private static AuditRecord record(String resource) {
        return new AuditRecord("UPLOAD", resource, 1001L, "IT", 1001L, 0L, 0L,
                "SUCCESS", 12L, "sha256", "it-trace");
    }
}
