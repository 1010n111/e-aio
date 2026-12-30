package com.eaio.it;

import static org.assertj.core.api.Assertions.assertThat;

import java.io.IOException;
import java.lang.reflect.Proxy;
import java.time.Instant;
import java.util.List;
import java.util.Map;
import java.util.UUID;
import java.util.concurrent.atomic.AtomicReference;

import com.eaio.approval.api.ApprovalApi;
import com.eaio.approval.api.dto.ApprovalTaskDTO;
import com.eaio.common.api.PageResult;
import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;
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
class OaTodoIT extends IntegrationTestBase {

    private static final AtomicReference<PageResult<ApprovalTaskDTO>> APPROVAL_PAGE = new AtomicReference<>();

    @TestConfiguration
    static class ApprovalStub {
        @Bean
        @Primary
        ApprovalApi approvalApi() {
            return (ApprovalApi) Proxy.newProxyInstance(ApprovalApi.class.getClassLoader(),
                    new Class<?>[] {ApprovalApi.class}, (proxy, method, args) -> {
                        if ("getPending".equals(method.getName())) {
                            PageResult<ApprovalTaskDTO> page = APPROVAL_PAGE.get();
                            return page == null ? PageResult.empty(1, 20) : page;
                        }
                        throw new UnsupportedOperationException(method.getName());
                    });
        }
    }

    @LocalServerPort
    private int port;

    @Autowired
    private JdbcTemplate jdbc;

    @Test
    @DisplayName("外部待办写入幂等，列表与计数合并审批预览并正确标记截断")
    void externalTodoAggregatesApproval() throws IOException {
        long userId = jdbc.queryForObject(
                "select id from eaio_iam.sys_user where super_admin = true and deleted = false order by id limit 1",
                Long.class);
        String sourceId = "it-ext-" + UUID.randomUUID();
        JsonNode created = postJson("/api/oa/todo/CreateExternal",
                "{\"userId\":" + userId + ",\"sourceType\":\"PORTAL_HANDOVER\",\"sourceId\":\"" + sourceId
                        + "\",\"title\":\"交接待办 100%\",\"priority\":\"NORMAL\"}", true);
        assertThat(created.path("code").asInt()).isZero();
        long todoId = created.path("data").asLong();
        JsonNode again = postJson("/api/oa/todo/CreateExternal",
                "{\"userId\":" + userId + ",\"sourceType\":\"PORTAL_HANDOVER\",\"sourceId\":\"" + sourceId
                        + "\",\"title\":\"交接待办 100%\"}", true);
        assertThat(again.path("data").asLong()).isEqualTo(todoId);

        Instant due = Instant.parse("2026-12-31T02:00:00Z");
        ApprovalTaskDTO task = new ApprovalTaskDTO(9001L, 9002L, "approve", "审批", "PENDING", "APPROVE",
                due, null, "EXPENSE", "77", "报销审批", Map.of(), null, userId, 1L, "APPROVAL");
        APPROVAL_PAGE.set(PageResult.from(1, 20, 25, List.of(task)));

        JsonNode page = postJson("/api/oa/todo/GetMy",
                "{\"keyword\":\"100%\",\"pageNum\":1,\"pageSize\":10}", false);
        assertThat(page.path("code").asInt()).isZero();
        assertThat(page.path("data").path("records").size()).isGreaterThanOrEqualTo(1);
        boolean foundOwn = false;
        for (JsonNode record : page.path("data").path("records")) {
            if ("PORTAL_HANDOVER".equals(record.path("sourceType").asText())) {
                foundOwn = true;
                assertThat(record.path("title").asText()).isEqualTo("交接待办 100%");
            }
        }
        assertThat(foundOwn).isTrue();

        JsonNode all = postJson("/api/oa/todo/GetMy", "{\"pageNum\":1,\"pageSize\":50}", false);
        boolean foundApproval = false;
        for (JsonNode record : all.path("data").path("records")) {
            if ("APPROVAL".equals(record.path("sourceType").asText())
                    && "9001".equals(record.path("sourceId").asText())) {
                foundApproval = true;
                assertThat(record.path("approvalTruncated").asBoolean()).isTrue();
            }
        }
        assertThat(foundApproval).isTrue();

        JsonNode counts = postJson("/api/oa/todo/GetCounts", "{}", false);
        boolean hasApprovalCount = false;
        for (JsonNode item : counts.path("data")) {
            if ("APPROVAL".equals(item.path("sourceType").asText())) {
                hasApprovalCount = true;
                assertThat(item.path("count").asLong()).isEqualTo(25);
            }
        }
        assertThat(hasApprovalCount).isTrue();

        JsonNode done = postJson("/api/oa/todo/Complete",
                "{\"sourceType\":\"PORTAL_HANDOVER\",\"sourceId\":\"" + sourceId + "\"}", true);
        assertThat(done.path("code").asInt()).isZero();
        JsonNode repeat = postJson("/api/oa/todo/Complete",
                "{\"sourceType\":\"PORTAL_HANDOVER\",\"sourceId\":\"" + sourceId + "\"}", true);
        assertThat(repeat.path("code").asInt()).isZero();
        JsonNode cancelDone = postJson("/api/oa/todo/Cancel",
                "{\"sourceType\":\"PORTAL_HANDOVER\",\"sourceId\":\"" + sourceId + "\"}", true);
        assertThat(cancelDone.path("code").asInt()).isEqualTo(26003);
    }

    @Test
    @DisplayName("createExternal 拒绝非法来源与不存在的用户")
    void createExternalValidates() throws IOException {
        JsonNode wrongSource = postJson("/api/oa/todo/CreateExternal",
                "{\"userId\":1,\"sourceType\":\"SCHEDULE\",\"sourceId\":\"x\",\"title\":\"t\"}", true);
        assertThat(wrongSource.path("code").asInt()).isEqualTo(26004);
        JsonNode unknownUser = postJson("/api/oa/todo/CreateExternal",
                "{\"userId\":999999999,\"sourceType\":\"EXTERNAL\",\"sourceId\":\"x\",\"title\":\"t\"}", true);
        assertThat(unknownUser.path("code").asInt()).isEqualTo(26004);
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
