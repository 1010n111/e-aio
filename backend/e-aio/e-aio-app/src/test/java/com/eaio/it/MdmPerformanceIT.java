package com.eaio.it;

import static org.assertj.core.api.Assertions.assertThat;

import java.util.ArrayList;
import java.util.List;
import java.util.Map;

import javax.sql.DataSource;

import com.eaio.iam.api.dto.TenantContext;
import com.eaio.iam.application.context.TenantContextHolder;
import com.eaio.mdm.api.MasterDataApi;
import com.eaio.mdm.api.MdDistributionApi;
import com.eaio.mdm.api.MdVisibility;
import com.eaio.mdm.api.dto.DuplicateDetectCmd;
import com.eaio.mdm.api.dto.MasterDataCreateCmd;
import com.eaio.mdm.api.dto.MasterDataDTO;
import com.eaio.mdm.api.dto.MasterDataQuery;
import com.eaio.mdm.api.dto.MdChangeFeedPageDTO;
import com.eaio.mdm.api.dto.MdChangeFeedQuery;
import com.eaio.mdm.application.event.OutboxRelay;
import org.junit.jupiter.api.Assumptions;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.jdbc.core.JdbcTemplate;

@SpringBootTest
class MdmPerformanceIT extends IntegrationTestBase {

    private static final long PERF_INSTANCE_START = 8_600_000_000_000_000L;
    private static final int PERF_INSTANCE_COUNT = 100_000;
    private static final long PERF_FEED_START = 8_700_000_000_000_000L;
    private static final int PERF_FEED_COUNT = 500;
    private static final int SAMPLE_COUNT = 40;

    @Autowired
    private DataSource dataSource;

    @Autowired
    private MasterDataApi masterDataApi;

    @Autowired
    private MdDistributionApi distributionApi;

    @Autowired
    private OutboxRelay outboxRelay;

    private record Timing(long p95, long p99) {
    }

    @Test
    @DisplayName("#55 性能抽验：10 万实例下的读、分页、创建、查重、outbox 与 feed pull")
    void mdmPerformanceAcceptance() {
        Assumptions.assumeTrue(Boolean.getBoolean("eaio.performance"),
                "性能抽验默认关闭，使用 -Deaio.performance=true 显式执行");

        JdbcTemplate jdbc = new JdbcTemplate(dataSource);
        removePerfRows(jdbc);
        insertPerfInstances(jdbc);
        insertPerfFeedRows(jdbc);
        try {
            long instanceId = PERF_INSTANCE_START + 50_000L;
            Timing getActive = measure(SAMPLE_COUNT, () -> {
                assertThat(masterDataApi.getActive(null, "material", instanceId)).isPresent();
            });
            Timing getActiveByCode = measure(SAMPLE_COUNT, () -> {
                assertThat(masterDataApi.getActiveByCode(null, "material", "PERF-00050000")).isPresent();
            });
            Timing getPage = measure(SAMPLE_COUNT, () -> {
                var page = masterDataApi.getPage(null,
                        new MasterDataQuery("material", null, "性能物料500", null, null, null, null, null, 1, 20));
                assertThat(page.getRecords()).isNotEmpty();
            });
            Timing create = measureCreate();
            Timing detect = measure(SAMPLE_COUNT, () -> masterDataApi.detectDuplicates(null,
                    new DuplicateDetectCmd("material", null, null, "性能物料50000", Map.of(), true)));
            Timing feedPull = measure(SAMPLE_COUNT, () -> {
                MdChangeFeedPageDTO page = distributionApi.pull(
                        new MdChangeFeedQuery("it-perf-feed", PERF_FEED_START - 1, PERF_FEED_COUNT));
                assertThat(page.items()).hasSize(PERF_FEED_COUNT);
            });
            long outboxLatencyMs = measureOutboxLatency();

            System.out.printf("PERF getActive_p95_ms=%d p99_ms=%d getActiveByCode_p95_ms=%d p99_ms=%d"
                    + " getPage_p95_ms=%d p99_ms=%d create_p95_ms=%d p99_ms=%d"
                    + " detectDuplicates_p95_ms=%d p99_ms=%d feedPull500_p95_ms=%d p99_ms=%d"
                    + " outbox_latency_ms=%d%n",
                    getActive.p95(), getActive.p99(), getActiveByCode.p95(), getActiveByCode.p99(),
                    getPage.p95(), getPage.p99(), create.p95(), create.p99(), detect.p95(), detect.p99(),
                    feedPull.p95(), feedPull.p99(), outboxLatencyMs);
            assertThat(getActive.p95()).as("getActive P95").isLessThan(10L);
            assertThat(getActiveByCode.p95()).as("getActiveByCode P95").isLessThan(10L);
            assertThat(getPage.p95()).as("getPage P95").isLessThan(100L);
            assertThat(create.p95()).as("create P95").isLessThan(100L);
            assertThat(detect.p95()).as("detectDuplicates P95").isLessThan(800L);
            assertThat(feedPull.p95()).as("feed pull 500 P95").isLessThan(200L);
            assertThat(outboxLatencyMs).as("outbox 投递延迟").isLessThan(5_000L);
        } finally {
            removePerfRows(jdbc);
        }
    }

    private Timing measureCreate() {
        String suffix = Long.toString(System.nanoTime());
        return measure(SAMPLE_COUNT, () -> {
            MasterDataCreateCmd cmd = new MasterDataCreateCmd("account_subject",
                    "PERFCREATE-" + suffix + "-" + System.nanoTime(), "性能创建", null, MdVisibility.GLOBAL,
                    Map.of("subject_type", "ASSET", "direction", "DEBIT"), "perf");
            MasterDataDTO created = withTenant(null, () -> masterDataApi.create(cmd));
            assertThat(created.id()).isNotNull();
        });
    }

    private long measureOutboxLatency() {
        String code = "PERFCREATE-OUTBOX-" + System.nanoTime();
        MasterDataDTO created = withTenant(null, () -> masterDataApi.create(new MasterDataCreateCmd(
                "account_subject", code, "性能事件", null, MdVisibility.GLOBAL,
                Map.of("subject_type", "ASSET", "direction", "DEBIT"), "perf")));
        long started = System.nanoTime();
        withTenant(null, () -> masterDataApi.submit(created.id(), "perf"));
        outboxRelay.pollOnce();
        JdbcTemplate jdbc = new JdbcTemplate(dataSource);
        Long delivered = jdbc.queryForObject("select count(*) from eaio_mdm.md_outbox"
                + " where aggregate_id = ? and status = 'DELIVERED'", Long.class, created.id());
        long elapsedMs = (System.nanoTime() - started) / 1_000_000L;
        assertThat(delivered).as("outbox 应已投递").isEqualTo(1L);
        return elapsedMs;
    }

    private void insertPerfInstances(JdbcTemplate jdbc) {
        long started = System.nanoTime();
        jdbc.update("""
                INSERT INTO eaio_mdm.md_instance
                    (id, type_id, type_code, code, name, name_norm, category_id, org_id, visibility,
                     status, attrs, version, deleted, created_by, updated_by)
                SELECT ? + g, 1, 'material', 'PERF-' || lpad(g::text, 8, '0'), '性能物料' || g,
                       '性能物料' || g, NULL, NULL, 'GLOBAL', 'ACTIVE', '{}'::jsonb, 0, false, 0, 0
                FROM generate_series(0, 99999) AS g
                """, PERF_INSTANCE_START);
        jdbc.execute("ANALYZE eaio_mdm.md_instance");
        long elapsedMs = (System.nanoTime() - started) / 1_000_000L;
        System.out.printf("PERF instance_rows_inserted=%d elapsed_ms=%d%n", PERF_INSTANCE_COUNT, elapsedMs);
    }

    private void insertPerfFeedRows(JdbcTemplate jdbc) {
        jdbc.update("""
                INSERT INTO eaio_mdm.md_change_feed
                    (id, event_id, type_code, instance_id, code, operation, org_id, payload_json,
                     occurred_at, created_at)
                SELECT ? + g, 'perf-feed-' || g, 'material', NULL, 'PERF-FEED', 'UPDATE', NULL,
                       '{}'::jsonb, now(), now()
                FROM generate_series(0, 499) AS g
                """, PERF_FEED_START);
    }

    private void removePerfRows(JdbcTemplate jdbc) {
        jdbc.update("DELETE FROM eaio_mdm.md_instance WHERE id >= ? AND id < ?", PERF_INSTANCE_START,
                PERF_INSTANCE_START + PERF_INSTANCE_COUNT);
        jdbc.update("DELETE FROM eaio_mdm.md_instance WHERE code LIKE 'PERFCREATE-%'");
        jdbc.update("DELETE FROM eaio_mdm.md_change_feed WHERE id >= ? AND id < ?", PERF_FEED_START,
                PERF_FEED_START + PERF_FEED_COUNT);
        jdbc.update("DELETE FROM eaio_mdm.md_change_feed WHERE event_id LIKE 'perf-feed-%'");
    }

    private Timing measure(int samples, Runnable operation) {
        for (int i = 0; i < 10; i++) {
            operation.run();
        }
        List<Long> elapsedNanos = new ArrayList<>(samples);
        for (int i = 0; i < samples; i++) {
            long started = System.nanoTime();
            operation.run();
            elapsedNanos.add(System.nanoTime() - started);
        }
        elapsedNanos.sort(Long::compareTo);
        return new Timing(percentileMillis(elapsedNanos, 0.95D), percentileMillis(elapsedNanos, 0.99D));
    }

    private static long percentileMillis(List<Long> sortedNanos, double percentile) {
        int index = Math.min(sortedNanos.size() - 1, (int) Math.ceil(sortedNanos.size() * percentile) - 1);
        return (sortedNanos.get(index) + 999_999L) / 1_000_000L;
    }

    private <T> T withTenant(Long orgId, java.util.function.Supplier<T> action) {
        TenantContextHolder.set(new TenantContext(1L, "admin", orgId, "/", true, "it", 0));
        try {
            return action.get();
        } finally {
            TenantContextHolder.clear();
        }
    }
}
