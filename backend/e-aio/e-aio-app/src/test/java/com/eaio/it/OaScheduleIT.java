package com.eaio.it;

import static org.assertj.core.api.Assertions.assertThat;

import java.io.IOException;
import java.lang.reflect.Proxy;
import java.time.Instant;
import java.time.temporal.ChronoUnit;
import java.util.UUID;

import com.eaio.iam.api.UserApi;
import com.eaio.iam.api.dto.UserBriefDTO;
import com.eaio.oa.schedule.ScheduleService;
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
class OaScheduleIT extends IntegrationTestBase {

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
                            Long id = (Long) args[0];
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
    private ScheduleService scheduleService;

    private final ObjectMapper objectMapper = new ObjectMapper();
    private final String marker = "IT日程-" + UUID.randomUUID();

    @AfterEach
    void cleanup() {
        jdbc.update("DELETE FROM eaio_oa.todo t WHERE t.source_type = 'SCHEDULE' AND EXISTS ("
                + " SELECT 1 FROM eaio_oa.schedule s WHERE s.title LIKE ?"
                + " AND t.source_id LIKE s.id::text || ':%')", marker + "%");
        jdbc.update("DELETE FROM eaio_oa.schedule_participant WHERE schedule_id IN"
                + " (SELECT id FROM eaio_oa.schedule WHERE title LIKE ?)", marker + "%");
        jdbc.update("DELETE FROM eaio_oa.schedule WHERE title LIKE ?", marker + "%");
    }

    @Test
    @DisplayName("日程 CRUD、日历、响应与提醒幂等")
    void scheduleCrudCalendarRespondAndReminder() throws IOException {
        long userId = adminId();
        Instant start = Instant.now().plus(10, ChronoUnit.MINUTES);
        Instant end = start.plus(1, ChronoUnit.HOURS);
        String body = "{\"title\":\"" + marker + "\",\"description\":\"IT\",\"startTime\":\"" + start
                + "\",\"endTime\":\"" + end + "\",\"allDay\":false,\"location\":\"301\",\"visibility\":\"TEAM\","
                + "\"reminderMinutes\":15,\"participantIds\":[" + userId + "]}";

        JsonNode created = post("/api/oa/schedule/Save", body);
        assertThat(created.path("code").asInt()).isZero();
        long scheduleId = created.path("data").path("id").asLong();
        assertThat(scheduleId).isPositive();

        JsonNode page = post("/api/oa/schedule/GetPage",
                "{\"keyword\":\"" + marker + "\",\"pageNum\":1,\"pageSize\":10}");
        assertThat(page.path("code").asInt()).isZero();
        assertThat(page.path("data").path("records").size()).isGreaterThanOrEqualTo(1);

        JsonNode calendar = post("/api/oa/schedule/GetCalendar",
                "{\"start\":\"" + start.minus(1, ChronoUnit.HOURS) + "\",\"end\":\""
                        + end.plus(1, ChronoUnit.HOURS) + "\",\"scope\":\"MY\"}");
        assertThat(calendar.path("code").asInt()).isZero();
        boolean found = false;
        for (JsonNode item : calendar.path("data")) {
            if (item.path("id").asLong() == scheduleId) {
                found = true;
            }
        }
        assertThat(found).isTrue();

        JsonNode detail = post("/api/oa/schedule/Get", "{\"id\":" + scheduleId + "}");
        assertThat(detail.path("code").asInt()).isZero();
        assertThat(detail.path("data").path("participants").size()).isGreaterThanOrEqualTo(1);

        JsonNode respond = post("/api/oa/schedule/Respond",
                "{\"scheduleId\":" + scheduleId + ",\"response\":\"ACCEPTED\"}");
        assertThat(respond.path("code").asInt()).isZero();

        scheduleService.remindDueSchedules();
        Integer firstCount = jdbc.queryForObject(
                "SELECT count(*) FROM eaio_oa.todo WHERE source_type = 'SCHEDULE' AND source_id = ?"
                        + " AND deleted = FALSE",
                Integer.class, scheduleId + ":" + userId);
        assertThat(firstCount).isGreaterThanOrEqualTo(1);

        scheduleService.remindDueSchedules();
        Integer secondCount = jdbc.queryForObject(
                "SELECT count(*) FROM eaio_oa.todo WHERE source_type = 'SCHEDULE' AND source_id = ?"
                        + " AND deleted = FALSE",
                Integer.class, scheduleId + ":" + userId);
        assertThat(secondCount).isEqualTo(firstCount);

        JsonNode deleted = post("/api/oa/schedule/Delete", "{\"id\":" + scheduleId + "}");
        assertThat(deleted.path("code").asInt()).isZero();
        JsonNode afterDelete = post("/api/oa/schedule/Get", "{\"id\":" + scheduleId + "}");
        assertThat(afterDelete.path("code").asInt()).isEqualTo(26011);
    }

    @Test
    @DisplayName("日历区间超过 366 天返回 26012")
    void calendarSpanLimited() throws IOException {
        JsonNode result = post("/api/oa/schedule/GetCalendar",
                "{\"start\":\"2026-01-01T00:00:00Z\",\"end\":\"2027-02-01T00:00:00Z\",\"scope\":\"MY\"}");
        assertThat(result.path("code").asInt()).isEqualTo(26012);
    }

    private long adminId() {
        return jdbc.queryForObject(
                "select id from eaio_iam.sys_user where super_admin = true and deleted = false order by id limit 1",
                Long.class);
    }

    private JsonNode post(String path, String body) throws IOException {
        String response = RestClient.create("http://localhost:" + port)
                .post().uri(path)
                .contentType(MediaType.APPLICATION_JSON)
                .header("Idempotency-Key", UUID.randomUUID().toString())
                .body(body).retrieve().body(String.class);
        return objectMapper.readTree(response);
    }
}
