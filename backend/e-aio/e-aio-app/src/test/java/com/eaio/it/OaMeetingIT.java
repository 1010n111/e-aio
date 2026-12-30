package com.eaio.it;

import static org.assertj.core.api.Assertions.assertThat;

import java.io.IOException;
import java.lang.reflect.Proxy;
import java.time.Instant;
import java.time.LocalDate;
import java.time.ZoneOffset;
import java.time.temporal.ChronoUnit;
import java.util.ArrayList;
import java.util.List;
import java.util.UUID;
import java.util.concurrent.Callable;
import java.util.concurrent.CountDownLatch;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;
import java.util.concurrent.Future;
import java.util.concurrent.TimeUnit;
import java.util.concurrent.atomic.AtomicInteger;

import com.eaio.iam.api.UserApi;
import com.eaio.iam.api.dto.UserBriefDTO;
import com.eaio.oa.meeting.MeetingService;
import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.test.context.TestConfiguration;
import org.springframework.boot.test.web.server.LocalServerPort;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Primary;
import org.springframework.http.MediaType;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.web.client.RestClient;

@SpringBootTest(webEnvironment = SpringBootTest.WebEnvironment.RANDOM_PORT)
class OaMeetingIT extends IntegrationTestBase {

    @TestConfiguration
    static class UserApiStub {
        @Bean
        @Primary
        UserApi userApi() {
            return (UserApi) Proxy.newProxyInstance(UserApi.class.getClassLoader(),
                    new Class<?>[] {UserApi.class}, (proxy, method, args) -> {
                        if ("batchGet".equals(method.getName())) {
                            @SuppressWarnings("unchecked")
                            java.util.Collection<Long> ids = (java.util.Collection<Long>) args[0];
                            return ids.stream()
                                    .map(id -> new UserBriefDTO(id, "u" + id, "昵称" + id, "姓名" + id, null))
                                    .toList();
                        }
                        if ("get".equals(method.getName())) {
                            return java.util.Optional.empty();
                        }
                        throw new UnsupportedOperationException(method.getName());
                    });
        }
    }

    @LocalServerPort
    private int port;

    @Autowired
    private JdbcTemplate jdbc;

    @Autowired
    private MeetingService meetingService;

    private final ObjectMapper objectMapper = new ObjectMapper();
    private final String marker = "IT会议-" + UUID.randomUUID().toString().substring(0, 8);
    private final RestClient restClient = RestClient.create();

    @AfterEach
    void cleanup() {
        jdbc.update("DELETE FROM eaio_oa.meeting_minutes WHERE booking_id IN"
                + " (SELECT id FROM eaio_oa.meeting_booking WHERE title LIKE ?)", marker + "%");
        jdbc.update("DELETE FROM eaio_oa.todo t WHERE t.source_type = 'MEETING' AND EXISTS ("
                + " SELECT 1 FROM eaio_oa.meeting_booking b WHERE b.title LIKE ?"
                + " AND t.source_id LIKE b.id::text || ':%')", marker + "%");
        jdbc.update("DELETE FROM eaio_oa.todo t WHERE t.source_type = 'SCHEDULE' AND EXISTS ("
                + " SELECT 1 FROM eaio_oa.schedule s WHERE s.source_type = 'MEETING'"
                + " AND s.source_id IN (SELECT b.id FROM eaio_oa.meeting_booking b WHERE b.title LIKE ?)"
                + " AND t.source_id LIKE s.id::text || ':%')", marker + "%");
        jdbc.update("DELETE FROM eaio_oa.schedule_participant WHERE schedule_id IN"
                + " (SELECT id FROM eaio_oa.schedule WHERE source_type = 'MEETING'"
                + " AND source_id IN (SELECT id FROM eaio_oa.meeting_booking WHERE title LIKE ?))",
                marker + "%");
        jdbc.update("DELETE FROM eaio_oa.schedule WHERE source_type = 'MEETING' AND source_id IN"
                + " (SELECT id FROM eaio_oa.meeting_booking WHERE title LIKE ?)", marker + "%");
        jdbc.update("DELETE FROM eaio_oa.meeting_booking WHERE title LIKE ?", marker + "%");
        jdbc.update("DELETE FROM eaio_oa.meeting_room WHERE code LIKE ?", marker + "%");
    }

    @Test
    @DisplayName("会议室 CRUD、预定、时间线、取消释放后重订与纪要发布")
    void roomBookingCancelTimelineAndMinutes() throws Exception {
        long roomId = createRoom("R1");
        Instant start = Instant.now().plus(2, ChronoUnit.HOURS).truncatedTo(ChronoUnit.MINUTES);
        Instant end = start.plus(1, ChronoUnit.HOURS);

        JsonNode booked = book(roomId, start, end, List.of(900001L));
        assertThat(booked.path("code").asInt()).isZero();
        long bookingId = booked.path("data").path("id").asLong();
        assertThat(bookingId).isPositive();

        JsonNode detail = post("/api/oa/meeting/Get", "{\"id\":" + bookingId + "}");
        assertThat(detail.path("code").asInt()).isZero();
        assertThat(detail.path("data").path("attendees")).hasSize(1);

        String date = LocalDate.now(ZoneOffset.UTC).toString();
        JsonNode timeline = post("/api/oa/meeting/GetTimeline",
                "{\"roomId\":" + roomId + ",\"date\":\"" + date + "\"}");
        assertThat(timeline.path("code").asInt()).isZero();
        assertThat(timeline.path("data").path("slots").size()).isGreaterThanOrEqualTo(1);

        JsonNode minutesSave = post("/api/oa/meetingMinutes/Save",
                "{\"bookingId\":" + bookingId + ",\"content\":\"纪要内容\",\"actionItems\":[]}");
        assertThat(minutesSave.path("code").asInt()).isZero();
        JsonNode minutesGet = post("/api/oa/meetingMinutes/Get",
                "{\"bookingId\":" + bookingId + "}");
        assertThat(minutesGet.path("code").asInt()).isZero();
        assertThat(minutesGet.path("data").path("status").asText()).isEqualTo("DRAFT");

        JsonNode publish = post("/api/oa/meetingMinutes/Publish",
                "{\"bookingId\":" + bookingId + "}");
        assertThat(publish.path("code").asInt()).isZero();
        assertThat(publish.path("data").path("status").asText()).isEqualTo("PUBLISHED");
        JsonNode republish = post("/api/oa/meetingMinutes/Publish",
                "{\"bookingId\":" + bookingId + "}");
        assertThat(republish.path("code").asInt()).isEqualTo(26030);
        JsonNode savePublished = post("/api/oa/meetingMinutes/Save",
                "{\"bookingId\":" + bookingId + ",\"content\":\"改\",\"actionItems\":[]}");
        assertThat(savePublished.path("code").asInt()).isEqualTo(26030);

        JsonNode cancel = post("/api/oa/meeting/Cancel", "{\"id\":" + bookingId + "}");
        assertThat(cancel.path("code").asInt()).isZero();

        JsonNode rebook = book(roomId, start, end, List.of());
        assertThat(rebook.path("code").asInt()).isZero();
        long rebookId = rebook.path("data").path("id").asLong();
        assertThat(rebookId).isNotEqualTo(bookingId);
    }

    @Test
    @DisplayName("50 并发同会议室同时段仅 1 个成功")
    void concurrentBookingOnlyOneSucceeds() throws Exception {
        long roomId = createRoom("R2");
        Instant start = Instant.now().plus(3, ChronoUnit.HOURS).truncatedTo(ChronoUnit.MINUTES);
        Instant end = start.plus(1, ChronoUnit.HOURS);
        String body = bookingBody(roomId, start, end, List.of());

        int threads = 50;
        ExecutorService pool = Executors.newFixedThreadPool(threads);
        CountDownLatch ready = new CountDownLatch(threads);
        CountDownLatch startGate = new CountDownLatch(1);
        AtomicInteger success = new AtomicInteger();
        AtomicInteger conflict = new AtomicInteger();
        List<Future<?>> futures = new ArrayList<>();
        for (int i = 0; i < threads; i++) {
            futures.add(pool.submit((Callable<Void>) () -> {
                ready.countDown();
                startGate.await();
                JsonNode result = postRaw("/api/oa/meeting/Book", body);
                int code = result.path("code").asInt();
                if (code == 0) {
                    success.incrementAndGet();
                } else if (code == 26024) {
                    conflict.incrementAndGet();
                }
                return null;
            }));
        }
        assertThat(ready.await(10, TimeUnit.SECONDS)).isTrue();
        startGate.countDown();
        for (Future<?> future : futures) {
            future.get(60, TimeUnit.SECONDS);
        }
        pool.shutdown();
        assertThat(success.get()).isEqualTo(1);
        assertThat(conflict.get()).isEqualTo(threads - 1);
    }

    @Test
    @DisplayName("过期 BOOKED 预定由结束任务置为 FINISHED")
    void finishJobMarksExpired() throws Exception {
        long roomId = createRoom("R3");
        Instant start = Instant.now().minus(2, ChronoUnit.HOURS);
        Instant end = Instant.now().minus(1, ChronoUnit.HOURS);
        JsonNode booked = book(roomId, start, end, List.of());
        assertThat(booked.path("code").asInt()).isZero();
        long bookingId = booked.path("data").path("id").asLong();

        meetingService.finishExpired();
        JsonNode detail = post("/api/oa/meeting/Get", "{\"id\":" + bookingId + "}");
        assertThat(detail.path("data").path("status").asText()).isEqualTo("FINISHED");
    }

    private long createRoom(String suffix) throws IOException {
        String code = marker + "-" + suffix;
        String body = "{\"code\":\"" + code + "\",\"name\":\"" + marker + suffix
                + "\",\"orgId\":0,\"capacity\":10,\"location\":\"3F\",\"status\":\"ENABLED\"}";
        JsonNode result = post("/api/oa/meetingRoom/Save", body);
        assertThat(result.path("code").asInt()).isZero();
        return result.path("data").path("id").asLong();
    }

    private JsonNode book(long roomId, Instant start, Instant end, List<Long> attendees) throws IOException {
        return post("/api/oa/meeting/Book", bookingBody(roomId, start, end, attendees));
    }

    private String bookingBody(long roomId, Instant start, Instant end, List<Long> attendees) {
        String ids = attendees.stream().map(String::valueOf).reduce((a, b) -> a + "," + b).orElse("");
        return "{\"roomId\":" + roomId + ",\"title\":\"" + marker + "\",\"startTime\":\"" + start
                + "\",\"endTime\":\"" + end + "\",\"attendeeIds\":[" + ids + "],\"remark\":\"IT\"}";
    }

    private JsonNode post(String path, String body) throws IOException {
        return postRaw(path, body);
    }

    private JsonNode postRaw(String path, String body) throws IOException {
        String response = restClient.post().uri("http://localhost:" + port + path)
                .contentType(MediaType.APPLICATION_JSON)
                .header("Idempotency-Key", UUID.randomUUID().toString())
                .body(body).retrieve().body(String.class);
        return objectMapper.readTree(response);
    }
}
