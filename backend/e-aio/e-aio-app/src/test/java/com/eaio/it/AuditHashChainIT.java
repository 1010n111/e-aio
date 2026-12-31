package com.eaio.it;

import static org.assertj.core.api.Assertions.assertThat;

import com.eaio.EaioApplication;
import com.eaio.audit.api.AuditAction;
import com.eaio.audit.api.AuditApi;
import com.eaio.audit.api.AuditChainApi;
import com.eaio.audit.api.AuditNotifyPort;
import com.eaio.audit.api.AuditResult;
import com.eaio.audit.api.AuditSource;
import com.eaio.audit.api.dto.AuditEventCmd;
import com.eaio.audit.api.dto.ChainRootDTO;
import com.eaio.audit.api.dto.ChainVerifyCmd;
import com.eaio.audit.api.dto.ChainVerifyResultDTO;
import com.eaio.audit.api.dto.ProofExportCmd;
import com.eaio.audit.api.dto.UnfreezeCmd;
import com.eaio.audit.application.AuditChainService;
import com.eaio.audit.application.ChainFreezeRegistry;
import com.eaio.audit.config.AuditProperties;
import com.eaio.common.json.JsonUtils;
import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.security.MessageDigest;
import java.time.Instant;
import java.util.ArrayList;
import java.util.HexFormat;
import java.util.List;
import java.util.Map;
import java.util.UUID;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.WebApplicationType;
import org.springframework.boot.builder.SpringApplicationBuilder;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.test.context.TestConfiguration;
import org.springframework.context.ConfigurableApplicationContext;
import org.springframework.context.annotation.Bean;
import org.springframework.core.env.Environment;
import org.springframework.jdbc.core.JdbcTemplate;

@SpringBootTest(webEnvironment = SpringBootTest.WebEnvironment.RANDOM_PORT)
class AuditHashChainIT extends IntegrationTestBase {

    private static final List<Map<String, Object>> NOTIFICATIONS =
            java.util.Collections.synchronizedList(new ArrayList<>());

    @TestConfiguration
    static class NotifyProbe {
        @Bean
        AuditNotifyPort auditNotifyPort() {
            return (category, channel, title, content, userIds, idempotencyKey) -> {
                Map<String, Object> call = new java.util.LinkedHashMap<>();
                call.put("category", category);
                call.put("channel", channel);
                call.put("title", title);
                call.put("content", content);
                call.put("userIds", userIds);
                call.put("idempotencyKey", idempotencyKey);
                NOTIFICATIONS.add(call);
                return 1L;
            };
        }
    }

    @Autowired
    private AuditApi auditApi;
    @Autowired
    private AuditChainApi chainApi;
    @Autowired
    private ChainFreezeRegistry freezeRegistry;
    @Autowired
    private AuditChainService chainService;
    @Autowired
    private AuditProperties props;
    @Autowired
    private JdbcTemplate jdbc;
    @Autowired
    private Environment environment;

    @Test
    void chainContinuesAcrossRestartTamperFreezesRootAndProofRecomputes() throws Exception {
        NOTIFICATIONS.clear();
        String chainKey = "IT-CHAIN-" + UUID.randomUUID();
        UUID firstUid = UUID.randomUUID();
        UUID secondUid = UUID.randomUUID();
        auditApi.record(event(firstUid, chainKey, Instant.now()));
        auditApi.record(event(secondUid, chainKey, Instant.now().plusMillis(1)));

        ChainVerifyResultDTO initial = chainApi.verify(new ChainVerifyCmd(chainKey, 0, 0, true));
        assertThat(initial.verified()).isTrue();
        assertThat(initial.checkedRows()).isEqualTo(2);
        String secondHash = rowHash(chainKey, 2);
        assertThat(chainApi.latestRoot(chainKey).rootHash()).isEqualTo(secondHash);
        ChainRootDTO root = chainApi.latestRoot(chainKey);
        assertThat(root).isNotNull();
        assertThat(root.verified()).isTrue();
        assertThat(root.rootHash()).isEqualTo(secondHash);

        UUID thirdUid = UUID.randomUUID();
        try (ConfigurableApplicationContext second = new SpringApplicationBuilder(EaioApplication.class)
                .web(WebApplicationType.NONE)
                .profiles("it")
                .registerShutdownHook(false)
                .properties(
                        "spring.datasource.url=" + environment.getProperty("spring.datasource.url"),
                        "spring.datasource.username=" + environment.getProperty("spring.datasource.username"),
                        "spring.datasource.password=" + environment.getProperty("spring.datasource.password"),
                        "spring.data.redis.host=" + environment.getProperty("spring.data.redis.host"),
                        "spring.data.redis.port=" + environment.getProperty("spring.data.redis.port"),
                        "eaio.id.worker-id=2")
                .run()) {
            second.getBean(AuditApi.class).record(event(thirdUid, chainKey, Instant.now().plusMillis(2)));
        }

        ChainVerifyResultDTO continued = chainApi.verify(new ChainVerifyCmd(chainKey, 0, 0, true));
        assertThat(continued.verified()).isTrue();
        assertThat(continued.checkedRows()).isEqualTo(3);
        assertThat(prevHash(chainKey, 3)).isEqualTo(secondHash);
        ChainRootDTO continuedRoot = chainApi.latestRoot(chainKey);
        assertThat(continuedRoot.verified()).isTrue();
        assertThat(continuedRoot.rootHash()).isEqualTo(rowHash(chainKey, 3));

        chainApi.exportProof(new ProofExportCmd(chainKey, 1, 3, "IT 举证导出"));
        assertProofRecomputed(chainKey, 3, continuedRoot.rootHash());

        setWormTriggers(false);
        try {
            jdbc.update("UPDATE eaio_audit.audit_event SET summary = 'tampered' WHERE event_uid = ?", secondUid);
        } finally {
            setWormTriggers(true);
        }

        ChainVerifyResultDTO mismatch = chainApi.verify(new ChainVerifyCmd(chainKey, 0, 0, true));
        assertThat(mismatch.verified()).isFalse();
        assertThat(mismatch.mismatchSeq()).isEqualTo(2L);
        assertThat(mismatch.mismatchType()).isEqualTo("ROW_HASH_MISMATCH");
        assertThat(freezeRegistry.isFrozen(chainKey)).isTrue();
        assertThat(jdbc.queryForObject(
                "SELECT count(*) FROM eaio_audit.audit_query_preset WHERE preset_code = ?",
                Long.class, ChainFreezeRegistry.FREEZE_PREFIX + chainKey)).isEqualTo(1L);

        String alertStatus = jdbc.queryForObject(
                "SELECT notify_status FROM eaio_audit.audit_alert WHERE rule_code = 'CHAIN_BROKEN'"
                        + " AND subject_key = ? ORDER BY created_at DESC LIMIT 1",
                String.class, chainKey);
        assertThat(alertStatus).isEqualTo("SENT");
        assertThat(NOTIFICATIONS).anySatisfy(call -> {
            assertThat(call.get("category")).isEqualTo("SECURITY");
            assertThat(call.get("channel")).isEqualTo("SITE");
            assertThat((String) call.get("idempotencyKey")).startsWith("audit-alert:");
        });

        chainService.unfreeze(new UnfreezeCmd(chainKey, "IT 解冻验收", "confirm"));
        assertThat(freezeRegistry.isFrozen(chainKey)).isFalse();
        assertThat(jdbc.queryForObject(
                "SELECT count(*) FROM eaio_audit.audit_query_preset WHERE preset_code = ? AND deleted = FALSE",
                Long.class, ChainFreezeRegistry.FREEZE_PREFIX + chainKey)).isZero();
    }

    private void assertProofRecomputed(String chainKey, long tail, String expectedRoot) throws IOException {
        Path dir = Path.of(props.getProof().getDir());
        String prefix = "audit-proof-" + chainKey + "-1-" + tail + "-";
        List<Path> files;
        try (var stream = Files.list(dir)) {
            files = stream.filter(p -> p.getFileName().toString().startsWith(prefix)
                    && p.getFileName().toString().endsWith(".jsonl")).toList();
        }
        assertThat(files).as("证明包 %s* 已生成", prefix).isNotEmpty();
        Path jsonl = files.get(files.size() - 1);
        String content = Files.readString(jsonl, StandardCharsets.UTF_8);
        String expectedFileSha = sha256Hex(content);
        String checksumLine = Files.readString(dir.resolve(jsonl.getFileName() + ".sha256"), StandardCharsets.UTF_8);
        assertThat(checksumLine.trim()).startsWith(expectedFileSha + "  ");

        List<String> lines = content.lines().toList();
        assertThat(lines.get(0)).contains("\"type\":\"PROOF_HEADER\"");
        assertThat(lines.get(lines.size() - 1)).contains("\"fileSha256\":\"" + sha256Hex(
                String.join("\n", lines.subList(0, lines.size() - 1)) + "\n") + "\"");
        String expectedPrev = null;
        String lastHash = null;
        int rows = 0;
        for (int i = 1; i < lines.size() - 1; i++) {
            Map<String, Object> item = JsonUtils.toMap(lines.get(i));
            assertThat(item.get("type")).isEqualTo("ROW");
            String prevHash = (String) item.get("prevHash");
            String canonical = (String) item.get("canonicalJson");
            String rowHash = (String) item.get("rowHash");
            if (expectedPrev != null) {
                assertThat(prevHash).isEqualTo(expectedPrev);
            }
            assertThat(sha256Hex(canonical + prevHash)).isEqualTo(rowHash);
            expectedPrev = rowHash;
            lastHash = rowHash;
            rows++;
        }
        assertThat(rows).isEqualTo((int) tail);
        assertThat(lastHash).isEqualTo(expectedRoot);
    }

    private void setWormTriggers(boolean enable) {
        String action = enable ? "ENABLE" : "DISABLE";
        jdbc.execute("ALTER TABLE eaio_audit.audit_event " + action + " TRIGGER ALL");
        jdbc.execute("DO $$ DECLARE p text; BEGIN FOR p IN "
                + "SELECT inhrelid::regclass::text FROM pg_inherits "
                + "WHERE inhparent = 'eaio_audit.audit_event'::regclass LOOP "
                + "EXECUTE 'ALTER TABLE ' || p || ' " + action + " TRIGGER ALL'; "
                + "END LOOP; END $$");
    }

    private String rowHash(String chainKey, long seq) {
        return jdbc.queryForObject("SELECT row_hash FROM eaio_audit.audit_event WHERE chain_key = ? AND chain_seq = ?",
                String.class, chainKey, seq);
    }

    private String prevHash(String chainKey, long seq) {
        return jdbc.queryForObject("SELECT prev_hash FROM eaio_audit.audit_event WHERE chain_key = ? AND chain_seq = ?",
                String.class, chainKey, seq);
    }

    private static String sha256Hex(String text) throws IOException {
        try {
            byte[] digest = MessageDigest.getInstance("SHA-256")
                    .digest(text.getBytes(StandardCharsets.UTF_8));
            return HexFormat.of().formatHex(digest);
        } catch (java.security.NoSuchAlgorithmException ex) {
            throw new IllegalStateException(ex);
        }
    }

    private static AuditEventCmd event(UUID uid, String chainKey, Instant occurredAt) {
        return new AuditEventCmd(uid, chainKey, occurredAt, 0L, "it", 0L, "it", AuditAction.CREATE,
                "IT_CHAIN", String.valueOf(uid), "chain-it", null, null, AuditResult.SUCCESS, null,
                null, null, null, null, null, null, AuditSource.SYNC);
    }
}
