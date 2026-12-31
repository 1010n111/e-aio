package com.eaio.it;

import static org.assertj.core.api.Assertions.assertThat;

import java.io.IOException;
import java.util.Map;
import java.util.UUID;

import com.eaio.portal.api.PortalApi;
import com.eaio.portal.api.dto.PreferenceDTO;
import com.eaio.iam.api.dto.TenantContext;
import com.eaio.iam.application.context.TenantContextHolder;
import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.test.web.server.LocalServerPort;
import org.springframework.http.MediaType;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.web.client.RestClient;

@SpringBootTest(webEnvironment = SpringBootTest.WebEnvironment.RANDOM_PORT)
class PortalProfileIT extends IntegrationTestBase {

    private static final ObjectMapper MAPPER = new ObjectMapper();

    @LocalServerPort
    private int port;

    @Autowired
    private JdbcTemplate jdbc;

    @Autowired
    private PortalApi portalApi;

    private long userId;

    @BeforeEach
    void setUp() {
        userId = OaItSupport.ensureAdmin(jdbc);
        jdbc.update("DELETE FROM eaio_portal.preference WHERE user_id = ?", userId);
        long orgId = 7700001L;
        jdbc.update("INSERT INTO eaio_iam.org_node (id, code, name, node_type, path, created_at) "
                        + "VALUES (?, ?, 'IT 个人中心组织', 'DEPT', '/7700001/', now()) "
                        + "ON CONFLICT (id) DO NOTHING",
                orgId, "IT-PROFILE-" + orgId);
        jdbc.update("DELETE FROM eaio_iam.user_org WHERE user_id = ? AND org_id = ?", userId, orgId);
        jdbc.update("INSERT INTO eaio_iam.user_org (id, user_id, org_id, is_primary, status, created_at) "
                        + "VALUES (?, ?, ?, true, 'ACTIVE', now())",
                Math.abs(UUID.randomUUID().hashCode()), userId, orgId);
    }

    @Test
    @DisplayName("资料展示映射主组织且不含密码字段，改密透传 iam 错误码，资料修改返回 27018")
    void profileGetChangePasswordAndUpdate() throws IOException {
        JsonNode profile = post("/api/portal/profile/Get", Map.of(), false);
        assertThat(profile.path("code").asInt()).isEqualTo(0);
        JsonNode data = profile.path("data");
        assertThat(data.path("userId").asLong()).isEqualTo(userId);
        assertThat(data.path("orgId").asLong()).isEqualTo(7700001L);
        assertThat(data.path("orgName").asText()).isEqualTo("IT 个人中心组织");
        assertThat(data.has("password")).isFalse();
        assertThat(data.has("passwordHash")).isFalse();

        JsonNode badPassword = post("/api/portal/profile/ChangePassword",
                Map.of("oldPassword", "WrongPassword1", "newPassword", "NewPassword123"), true);
        assertThat(badPassword.path("code").asInt()).isEqualTo(21008);

        JsonNode update = post("/api/portal/profile/Update", Map.of("nickname", "新昵称"), true);
        assertThat(update.path("code").asInt()).isEqualTo(27018);
    }

    @Test
    @DisplayName("偏好默认值合并、保存读取、PortalApi 可用及非法键/越界值校验")
    void preferenceDefaultsSaveReadAndValidation() throws IOException {
        JsonNode defaults = post("/api/portal/preference/Get", Map.of(), false).path("data").path("values");
        assertThat(defaults.path("theme").asText()).isEqualTo("light");
        assertThat(defaults.path("language").asText()).isEqualTo("zh-CN");
        assertThat(defaults.path("sidebarCollapsed").asBoolean()).isFalse();
        assertThat(defaults.path("messagePageSize").asInt()).isEqualTo(20);
        assertThat(defaults.path("messagePollSeconds").asInt()).isEqualTo(30);
        assertThat(defaults.path("notifyChannels").get(0).asText()).isEqualTo("SITE");

        JsonNode saved = post("/api/portal/preference/Save", Map.of("values", Map.of(
                "theme", "dark",
                "messagePageSize", 50,
                "notifyChannels", new String[] {"site", "email"})), true);
        assertThat(saved.path("code").asInt()).isEqualTo(0);

        TenantContextHolder.set(new TenantContext(userId, "admin", 7700001L, "/", true, "it", 0));
        PreferenceDTO apiPreferences;
        try {
            apiPreferences = portalApi.getPreferences();
        } finally {
            TenantContextHolder.clear();
        }
        assertThat(apiPreferences.values()).containsEntry("theme", "dark").containsEntry("messagePageSize", 50);

        JsonNode values = post("/api/portal/preference/Get", Map.of(), false).path("data").path("values");
        assertThat(values.path("theme").asText()).isEqualTo("dark");
        assertThat(values.path("messagePageSize").asInt()).isEqualTo(50);
        assertThat(values.path("messagePollSeconds").asInt()).isEqualTo(30);
        assertThat(values.path("notifyChannels").toString()).contains("SITE", "EMAIL");

        assertThat(post("/api/portal/preference/Save", Map.of("values", Map.of("unknownKey", 1)), true)
                .path("code").asInt()).isEqualTo(27016);
        assertThat(post("/api/portal/preference/Save", Map.of("values", Map.of("messagePageSize", 101)), true)
                .path("code").asInt()).isEqualTo(27017);
        assertThat(post("/api/portal/preference/Save", Map.of("values", Map.of("messagePollSeconds", 9)), true)
                .path("code").asInt()).isEqualTo(27017);
        assertThat(post("/api/portal/preference/Save",
                Map.of("values", Map.of("notifyChannels", new String[] {"SMS"})), true).path("code").asInt())
                .isEqualTo(27017);
    }

    private JsonNode post(String path, Object body, boolean idempotent) throws IOException {
        RestClient.RequestBodySpec spec = RestClient.create("http://localhost:" + port)
                .post().uri(path)
                .contentType(MediaType.APPLICATION_JSON);
        if (idempotent) {
            spec = spec.header("Idempotency-Key", UUID.randomUUID().toString());
        }
        return MAPPER.readTree(spec.body(MAPPER.writeValueAsString(body)).retrieve().body(String.class));
    }
}
