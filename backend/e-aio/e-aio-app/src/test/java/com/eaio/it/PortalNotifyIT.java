package com.eaio.it;

import static org.assertj.core.api.Assertions.assertThat;

import java.io.IOException;
import java.net.InetSocketAddress;
import java.nio.charset.StandardCharsets;
import java.util.ArrayList;
import java.util.List;
import java.util.UUID;
import java.util.concurrent.atomic.AtomicInteger;
import java.util.concurrent.atomic.AtomicReference;

import javax.sql.DataSource;

import com.eaio.common.id.IdGenerator;
import com.eaio.portal.api.NotifyApi;
import com.eaio.portal.api.dto.NotifySendCmd;
import com.eaio.portal.api.dto.NotifyTaskQuery;
import com.eaio.portal.notify.NotifyRelayJob;
import com.eaio.portal.notify.NotifyServiceImpl;
import com.eaio.portal.support.PortalProperties;
import com.sun.net.httpserver.HttpServer;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.jdbc.core.JdbcTemplate;

@SpringBootTest
class PortalNotifyIT extends IntegrationTestBase {

    @Autowired
    private DataSource dataSource;
    @Autowired
    private NotifyApi notifyApi;
    @Autowired
    private NotifyServiceImpl notifyService;
    @Autowired
    private NotifyRelayJob relayJob;
    @Autowired
    private PortalProperties properties;
    @Autowired
    private IdGenerator idGenerator;

    private JdbcTemplate jdbc;
    private HttpServer gateway;
    private final List<Long> userIds = new ArrayList<>();
    private final List<Long> taskIds = new ArrayList<>();
    private String keyPrefix;
    private String originalEmailUrl;
    private String originalWecomUrl;
    private final AtomicInteger gatewayStatus = new AtomicInteger(200);
    private final AtomicReference<String> lastPayload = new AtomicReference<>();

    @BeforeEach
    void setUp() throws IOException {
        jdbc = new JdbcTemplate(dataSource);
        OaItSupport.ensureAdmin(jdbc);
        keyPrefix = "it-portal-notify-" + UUID.randomUUID();
        originalEmailUrl = properties.getNotify().getEmail().getGatewayUrl();
        originalWecomUrl = properties.getNotify().getWecom().getWebhookUrl();
        gateway = HttpServer.create(new InetSocketAddress("127.0.0.1", 0), 0);
        gateway.createContext("/send", exchange -> {
            lastPayload.set(new String(exchange.getRequestBody().readAllBytes(), StandardCharsets.UTF_8));
            int code = gatewayStatus.get();
            exchange.sendResponseHeaders(code, -1);
            exchange.close();
        });
        gateway.start();
        properties.getNotify().getEmail().setGatewayUrl(
                "http://127.0.0.1:" + gateway.getAddress().getPort() + "/send");
    }

    @AfterEach
    void tearDown() {
        properties.getNotify().getEmail().setGatewayUrl(originalEmailUrl);
        properties.getNotify().getWecom().setWebhookUrl(originalWecomUrl);
        gateway.stop(0);
        for (Long taskId : taskIds) {
            jdbc.update("delete from eaio_portal.notify_task where id = ?", taskId);
        }
        for (Long userId : userIds) {
            jdbc.update("delete from eaio_iam.sys_user where id = ?", userId);
        }
        userIds.clear();
        taskIds.clear();
    }

    private long createUser(String suffix, String email, String mobile) {
        long id = idGenerator.nextId();
        jdbc.update("INSERT INTO eaio_iam.sys_user (id, username, nickname, status, user_type, source, "
                        + "super_admin, created_at, version, deleted, email, mobile) "
                        + "VALUES (?, ?, ?, 'ACTIVE', 'PERSON', 'LOCAL', false, now(), 0, false, ?, ?)",
                id, keyPrefix + "-" + suffix, "IT " + suffix, email, mobile);
        userIds.add(id);
        return id;
    }

    private NotifySendCmd emailCmd(List<Long> userIds, String key) {
        return new NotifySendCmd("SYSTEM", "EMAIL", null, "通知标题", "正文含 alice@example.com",
                null, userIds, null, null, null, null, null, null, key, null);
    }

    private String taskColumn(long taskId, String column) {
        return jdbc.queryForObject("select " + column + " from eaio_portal.notify_task where id = ?",
                String.class, taskId);
    }

    @Test
    @DisplayName("网关成功、幂等键与列表地址脱敏")
    void gatewaySuccessIdempotencyAndMasking() {
        long user = createUser("u1", "alice@example.com", "13800000000");
        String key = keyPrefix + "-ok";

        long taskId = notifyApi.send(emailCmd(List.of(user), key));
        taskIds.add(taskId);
        assertThat(notifyApi.send(emailCmd(List.of(user), key))).isEqualTo(taskId);
        assertThat(jdbc.queryForObject("select count(1) from eaio_portal.notify_task where idempotency_key = ?",
                Integer.class, key)).isEqualTo(1);
        assertThat(taskColumn(taskId, "status")).isEqualTo("PENDING");
        assertThat(taskColumn(taskId, "receiver_address")).isEqualTo("alice@example.com");

        relayJob.relay();
        assertThat(taskColumn(taskId, "status")).isEqualTo("SENT");
        assertThat(taskColumn(taskId, "sent_at")).isNotNull();
        assertThat(lastPayload.get()).contains("\"channel\":\"EMAIL\"", "\"to\":\"alice@example.com\"",
                "\"taskId\":" + taskId);

        var page = notifyService.getTaskPage(new NotifyTaskQuery("EMAIL", "SENT", 1, 20));
        assertThat(page.getRecords()).anySatisfy(row -> {
            assertThat(row.id()).isEqualTo(taskId);
            assertThat(row.receiverAddressMasked()).isEqualTo("a****@example.com");
        });
    }

    @Test
    @DisplayName("失败退避、重试、FAILED 终态与脱敏审计")
    void failureBackoffRetryAndFailedAudit() {
        long user = createUser("u2", "bob@example.com", "13900000000");
        gatewayStatus.set(500);
        long taskId = notifyApi.send(emailCmd(List.of(user), keyPrefix + "-fail"));
        taskIds.add(taskId);

        relayJob.relay();
        assertThat(taskColumn(taskId, "status")).isEqualTo("PENDING");
        assertThat(taskColumn(taskId, "attempts")).isEqualTo("1");
        assertThat(taskColumn(taskId, "last_error")).isEqualTo("HTTP_500");
        assertThat(taskColumn(taskId, "next_retry_at")).isNotNull();

        jdbc.update("update eaio_portal.notify_task set next_retry_at = null where id = ?", taskId);
        relayJob.relay();
        assertThat(taskColumn(taskId, "attempts")).isEqualTo("2");
        assertThat(taskColumn(taskId, "status")).isEqualTo("PENDING");

        jdbc.update("update eaio_portal.notify_task set next_retry_at = null where id = ?", taskId);
        relayJob.relay();
        assertThat(taskColumn(taskId, "status")).isEqualTo("FAILED");
        assertThat(taskColumn(taskId, "attempts")).isEqualTo("3");
        assertThat(jdbc.queryForObject("select count(1) from eaio_platform.audit_event where target_id = ?",
                Integer.class, String.valueOf(taskId)))
                .isGreaterThanOrEqualTo(1);
        assertThat(jdbc.queryForObject(
                "select count(1) from eaio_platform.audit_event where target_id = ? "
                        + "and after_value::text like '%bob@example.com%'",
                Integer.class, String.valueOf(taskId))).isZero();
    }

    @Test
    @DisplayName("未配置渠道与缺失地址产生 SKIPPED 且不假成功")
    void skippedChannelAndMissingAddress() {
        long user = createUser("u3", null, null);
        properties.getNotify().getWecom().setWebhookUrl(null);

        long wecomTask = notifyApi.send(new NotifySendCmd("SYSTEM", "WECOM", null, "标题", "正文",
                null, List.of(user), null, null, null, null, null, null, keyPrefix + "-wecom", null));
        taskIds.add(wecomTask);
        assertThat(taskColumn(wecomTask, "status")).isEqualTo("SKIPPED");
        assertThat(taskColumn(wecomTask, "last_error")).isEqualTo("CHANNEL_NOT_CONFIGURED");

        long emailTask = notifyApi.send(emailCmd(List.of(user), keyPrefix + "-noaddr"));
        taskIds.add(emailTask);
        assertThat(taskColumn(emailTask, "status")).isEqualTo("SKIPPED");
        assertThat(taskColumn(emailTask, "last_error")).isEqualTo("NO_ADDRESS");
    }
}
