package com.eaio.it;

import static org.assertj.core.api.Assertions.assertThat;

import java.io.IOException;
import java.lang.reflect.Proxy;
import java.util.List;
import java.util.UUID;
import java.util.concurrent.atomic.AtomicBoolean;

import com.eaio.platform.api.NoticeApi;
import com.eaio.platform.application.NoticeApiImpl;
import com.eaio.portal.api.PortalErrorCode;
import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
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
class PortalWorkbenchIT extends IntegrationTestBase {

    private static final AtomicBoolean FAIL_NOTICES = new AtomicBoolean(false);

    @TestConfiguration
    static class NoticeFailureStub {
        @Bean
        @Primary
        NoticeApi noticeApi(NoticeApiImpl delegate) {
            return (NoticeApi) Proxy.newProxyInstance(NoticeApi.class.getClassLoader(),
                    new Class<?>[] {NoticeApi.class}, (proxy, method, args) -> {
                        if ("getUnread".equals(method.getName()) && FAIL_NOTICES.get()) {
                            throw new IllegalStateException("simulated notice failure");
                        }
                        return method.invoke(delegate, args);
                    });
        }
    }

    @LocalServerPort
    private int port;

    @Autowired
    private JdbcTemplate jdbc;

    private long userId;

    @BeforeEach
    void setUp() {
        userId = OaItSupport.ensureAdmin(jdbc);
        FAIL_NOTICES.set(false);
        ItSecurityConfig.setLimitedAuthorities(null);
        jdbc.update("DELETE FROM eaio_portal.quick_entry WHERE user_id = ?", userId);
        jdbc.update("DELETE FROM eaio_portal.message_recipient WHERE user_id = ?", userId);
        jdbc.update("DELETE FROM eaio_portal.message WHERE id NOT IN "
                + "(SELECT message_id FROM eaio_portal.message_recipient)");
    }

    @AfterEach
    void tearDown() {
        FAIL_NOTICES.set(false);
        ItSecurityConfig.setLimitedAuthorities(null);
    }

    @Test
    @DisplayName("工作台聚合各区块；单个上游失败写入 degradedSections 不影响整体 200")
    void aggregatesWorkbenchAndDegradesFailedSection() throws IOException {
        long messageId = 900000001L + Math.abs(UUID.randomUUID().hashCode() % 1000000);
        jdbc.update("INSERT INTO eaio_portal.message (id, category, title, content, published_at) "
                + "VALUES (?, 'SYSTEM', '测试消息', '内容', now())", messageId);
        jdbc.update("INSERT INTO eaio_portal.message_recipient (id, message_id, user_id, read) "
                + "VALUES (?, ?, ?, false)", messageId + 100000000L, messageId, userId);

        FAIL_NOTICES.set(true);
        JsonNode result = postJson("/api/portal/workbench/Get", "{}", false);
        assertThat(result.path("code").asInt()).isZero();
        JsonNode data = result.path("data");
        assertThat(data.path("profile").path("userId").asLong()).isEqualTo(userId);
        assertThat(data.path("profile").path("username").asText()).isNotBlank();
        assertThat(data.path("menus").isArray()).isTrue();
        assertThat(data.path("unreadMessageCount").asInt()).isGreaterThanOrEqualTo(1);
        JsonNode messages = data.path("recentMessages");
        assertThat(messages.size()).isGreaterThanOrEqualTo(1);
        boolean found = false;
        for (JsonNode item : messages) {
            if ("测试消息".equals(item.path("title").asText())) {
                found = true;
                assertThat(item.path("read").asBoolean()).isFalse();
            }
        }
        assertThat(found).isTrue();

        JsonNode degraded = data.path("degradedSections");
        assertThat(degraded.size()).isEqualTo(1);
        assertThat(degraded.get(0).path("section").asText()).isEqualTo("notices");
        assertThat(degraded.get(0).path("errorCode").asInt())
                .isEqualTo(PortalErrorCode.WORKBENCH_NOTICE_DEGRADED.getCode());
    }

    @Test
    @DisplayName("快捷入口覆盖保存、排序、软删与权限/路由校验")
    void savesReordersAndDeletesQuickEntries() throws IOException {
        String saveBody = "[{\"name\":\"待办\",\"icon\":\"Clock\",\"route\":\"/oa/todo\"},"
                + "{\"name\":\"公告\",\"icon\":\"Bell\",\"route\":\"/platform/notice\"}]";
        JsonNode saved = postJson("/api/portal/quickEntry/Save", saveBody, true);
        assertThat(saved.path("code").asInt()).isZero();

        JsonNode list = postJson("/api/portal/quickEntry/GetList", "{}", false);
        assertThat(list.path("code").asInt()).isZero();
        assertThat(list.path("data").size()).isEqualTo(2);
        long firstId = list.path("data").get(0).path("id").asLong();
        assertThat(list.path("data").get(0).path("sortOrder").asInt()).isZero();
        assertThat(list.path("data").get(0).path("name").asText()).isEqualTo("待办");
        assertThat(list.path("data").get(1).path("sortOrder").asInt()).isEqualTo(1);

        String reorder = "[{\"id\":" + firstId + ",\"name\":\"待办入口\",\"icon\":\"Clock\","
                + "\"route\":\"/oa/todo\"},{\"name\":\"用户\",\"route\":\"/iam/user\"}]";
        assertThat(postJson("/api/portal/quickEntry/Save", reorder, true).path("code").asInt()).isZero();
        JsonNode reordered = postJson("/api/portal/quickEntry/GetList", "{}", false).path("data");
        assertThat(reordered.size()).isEqualTo(2);
        assertThat(reordered.get(0).path("id").asLong()).isEqualTo(firstId);
        assertThat(reordered.get(0).path("name").asText()).isEqualTo("待办入口");
        assertThat(reordered.get(1).path("route").asText()).isEqualTo("/iam/user");

        JsonNode deleted = postJson("/api/portal/quickEntry/Delete", "{\"id\":" + firstId + "}", true);
        assertThat(deleted.path("code").asInt()).isZero();
        assertThat(postJson("/api/portal/quickEntry/GetList", "{}", false).path("data").size()).isEqualTo(1);
        assertThat(countQuickEntries(userId, firstId)).isEqualTo(1);

        JsonNode external = postJson("/api/portal/quickEntry/Save",
                "[{\"name\":\"外链\",\"route\":\"http://evil.com/oa\"}]", true);
        assertThat(external.path("code").asInt())
                .isEqualTo(PortalErrorCode.QUICK_ENTRY_DUPLICATE.getCode());

        ItSecurityConfig.setLimitedAuthorities(List.of());
        JsonNode forbidden = postJson("/api/portal/quickEntry/Save", saveBody, true);
        assertThat(forbidden.path("code").asInt()).isEqualTo(10403);
    }

    private int countQuickEntries(long uid, long id) {
        return jdbc.queryForObject("SELECT count(*) FROM eaio_portal.quick_entry "
                + "WHERE user_id = ? AND id = ? AND deleted = true", Integer.class, uid, id);
    }

    private JsonNode postJson(String path, String body, boolean withKey) throws IOException {
        RestClient.RequestBodySpec spec = RestClient.create("http://localhost:" + port)
                .post().uri(path)
                .contentType(MediaType.APPLICATION_JSON);
        if (withKey) {
            spec = spec.header("Idempotency-Key", UUID.randomUUID().toString());
        }
        String response = spec.body(body).retrieve().body(String.class);
        return new ObjectMapper().readTree(response);
    }
}
