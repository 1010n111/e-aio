package com.eaio.it;

import static org.assertj.core.api.Assertions.assertThat;

import java.util.ArrayList;
import java.util.List;

import org.junit.jupiter.api.Assumptions;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.test.web.server.LocalServerPort;
import org.springframework.http.MediaType;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.web.client.RestClient;

@SpringBootTest(webEnvironment = SpringBootTest.WebEnvironment.RANDOM_PORT)
class PortalPerformanceIT extends IntegrationTestBase {

    private static final long PERF_MESSAGE_ID_START = 9_100_000_000_000_000L;
    private static final int PERF_MESSAGE_COUNT = 100;
    private static final int SAMPLE_COUNT = 40;

    @Autowired
    private JdbcTemplate jdbc;

    @LocalServerPort
    private int port;

    @Test
    @DisplayName("#78 性能基线：工作台聚合、消息列表 100 条、未读数查询")
    void portalPerformanceBaseline() {
        Assumptions.assumeTrue(Boolean.getBoolean("eaio.performance"),
                "性能抽验默认关闭，使用 -Deaio.performance=true 显式执行");

        long userId = OaItSupport.ensureAdmin(jdbc);
        insertPerfRows(userId);
        try {
            long workbenchP95 = p95(SAMPLE_COUNT, () -> post("/api/portal/workbench/Get", "{}"));
            long messagePageP95 = p95(SAMPLE_COUNT,
                    () -> post("/api/portal/message/GetPage", "{\"pageNum\":1,\"pageSize\":100}"));
            long unreadP95 = p95(SAMPLE_COUNT, () -> post("/api/portal/message/GetUnreadCount", "{}"));

            System.out.printf("PERF portal_workbench_p95_ms=%d portal_message_page_100_p95_ms=%d"
                    + " portal_unread_count_p95_ms=%d%n", workbenchP95, messagePageP95, unreadP95);
            assertThat(workbenchP95).as("工作台聚合 P95").isLessThan(800L);
            assertThat(messagePageP95).as("消息列表 100 条 P95").isLessThan(300L);
            assertThat(unreadP95).as("未读数查询 P95").isLessThan(100L);
        } finally {
            removePerfRows(userId);
        }
    }

    private void post(String path, String body) {
        String response = RestClient.create("http://localhost:" + port)
                .post().uri(path)
                .contentType(MediaType.APPLICATION_JSON)
                .body(body)
                .retrieve()
                .body(String.class);
        assertThat(response).contains("\"code\":0");
    }

    private static long p95(int samples, Runnable operation) {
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
        int p95Index = Math.min(elapsedNanos.size() - 1, (int) Math.ceil(elapsedNanos.size() * 0.95D) - 1);
        return (elapsedNanos.get(p95Index) + 999_999L) / 1_000_000L;
    }

    private void insertPerfRows(long userId) {
        for (int i = 0; i < PERF_MESSAGE_COUNT; i++) {
            long id = PERF_MESSAGE_ID_START + i;
            jdbc.update("INSERT INTO eaio_portal.message (id, category, title, content, published_at) "
                    + "VALUES (?, 'SYSTEM', ?, 'perf', now())", id, "perf-" + i);
            jdbc.update("INSERT INTO eaio_portal.message_recipient (id, message_id, user_id, read) "
                    + "VALUES (?, ?, ?, false)", id + 1_000_000_000L, id, userId);
        }
    }

    private void removePerfRows(long userId) {
        jdbc.update("DELETE FROM eaio_portal.message_recipient WHERE user_id = ? AND message_id >= ?",
                userId, PERF_MESSAGE_ID_START);
        jdbc.update("DELETE FROM eaio_portal.message WHERE id >= ?", PERF_MESSAGE_ID_START);
    }
}
