package com.eaio.it;

import static org.assertj.core.api.Assertions.assertThat;

import java.time.Instant;
import java.util.Map;
import java.util.UUID;
import java.util.concurrent.ConcurrentHashMap;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;
import java.util.concurrent.Future;
import java.util.concurrent.TimeUnit;
import java.util.concurrent.atomic.AtomicBoolean;
import java.util.concurrent.atomic.AtomicInteger;
import java.util.concurrent.atomic.AtomicReference;

import com.eaio.oa.api.events.DocUploadedEvent;
import com.eaio.oa.event.OutboxAppender;
import com.eaio.oa.event.OutboxRelayService;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.test.context.TestConfiguration;
import org.springframework.context.annotation.Bean;
import org.springframework.context.event.EventListener;
import org.springframework.jdbc.core.JdbcTemplate;

@SpringBootTest(webEnvironment = SpringBootTest.WebEnvironment.RANDOM_PORT)
class OaOutboxIT extends IntegrationTestBase {

    private static final AtomicBoolean LISTENER_ENABLED = new AtomicBoolean(true);
    private static final AtomicReference<String> FAIL_EVENT_ID = new AtomicReference<>();
    private static final Map<String, AtomicInteger> RECEIVED = new ConcurrentHashMap<>();

    @TestConfiguration
    static class OutboxListenerConfig {

        @Bean
        OutboxTestListener outboxTestListener() {
            return new OutboxTestListener();
        }
    }

    static class OutboxTestListener {

        @EventListener
        void onDocUploaded(DocUploadedEvent event) {
            RECEIVED.computeIfAbsent(event.eventId(), key -> new AtomicInteger()).incrementAndGet();
            if (!LISTENER_ENABLED.get()) {
                return;
            }
            if (event.eventId().equals(FAIL_EVENT_ID.get())) {
                throw new IllegalStateException("it listener failure");
            }
        }
    }

    @Autowired
    private OutboxAppender outboxAppender;

    @Autowired
    private OutboxRelayService relayService;

    @Autowired
    private JdbcTemplate jdbc;

    @BeforeEach
    void resetState() {
        LISTENER_ENABLED.set(true);
        FAIL_EVENT_ID.set(null);
        RECEIVED.clear();
    }

    @Test
    void relayPublishesAndMarksPublished() {
        String eventId = appendEvent();

        int processed = relayService.relayOnce();

        assertThat(processed).isGreaterThanOrEqualTo(1);
        assertThat(RECEIVED.get(eventId)).isNotNull();
        assertThat(RECEIVED.get(eventId).get()).isOne();
        Map<String, Object> row = row(eventId);
        assertThat(row.get("status")).isEqualTo("PUBLISHED");
        assertThat(row.get("delivered_at")).isNotNull();
    }

    @Test
    void listenerFailureRetriesThenGoesDead() {
        String eventId = appendEvent();
        FAIL_EVENT_ID.set(eventId);

        String status = "PENDING";
        int attempts = 0;
        for (int i = 1; i <= 5; i++) {
            jdbc.update("UPDATE eaio_oa.event_outbox SET next_retry_at = now() WHERE event_id = ?", eventId);
            relayService.relayOnce();
            Map<String, Object> row = row(eventId);
            status = String.valueOf(row.get("status"));
            attempts = ((Number) row.get("attempts")).intValue();
            if ("DEAD".equals(status)) {
                break;
            }
        }

        assertThat(status).isEqualTo("DEAD");
        assertThat(attempts).isEqualTo(5);
        assertThat(RECEIVED.get(eventId).get()).isEqualTo(5);
    }

    @Test
    void relayMarksPublishedWithoutEffectiveSubscriberFailure() {
        LISTENER_ENABLED.set(false);
        String eventId = appendEvent();

        relayService.relayOnce();

        assertThat(row(eventId).get("status")).isEqualTo("PUBLISHED");
    }

    @Test
    void concurrentRelayDoesNotRedeliver() throws Exception {
        String eventId = appendEvent();
        ExecutorService pool = Executors.newFixedThreadPool(2);
        try {
            Future<Integer> first = pool.submit(relayService::relayOnce);
            Future<Integer> second = pool.submit(relayService::relayOnce);
            first.get(30, TimeUnit.SECONDS);
            second.get(30, TimeUnit.SECONDS);
        } finally {
            pool.shutdownNow();
        }

        assertThat(RECEIVED.get(eventId)).isNotNull();
        assertThat(RECEIVED.get(eventId).get()).isOne();
        assertThat(row(eventId).get("status")).isEqualTo("PUBLISHED");
    }

    private String appendEvent() {
        String eventId = "it-outbox-" + UUID.randomUUID();
        long docId = 900000L + Math.abs(UUID.randomUUID().getMostSignificantBits() % 100000L);
        outboxAppender.append(new DocUploadedEvent(eventId, docId, docId + 1, "it.txt", 1L, 1L, 1,
                Instant.now()));
        return eventId;
    }

    private Map<String, Object> row(String eventId) {
        return jdbc.queryForMap("SELECT status, attempts, delivered_at FROM eaio_oa.event_outbox "
                + "WHERE event_id = ?", eventId);
    }
}
