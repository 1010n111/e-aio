package com.eaio.portal.notify;

import static org.assertj.core.api.Assertions.assertThat;

import java.io.IOException;
import java.net.InetSocketAddress;
import java.nio.charset.StandardCharsets;
import java.util.Map;
import java.util.concurrent.atomic.AtomicInteger;
import java.util.concurrent.atomic.AtomicReference;

import com.eaio.common.json.JsonUtils;
import com.eaio.portal.infrastructure.persistence.entity.NotifyTaskEntity;
import com.eaio.portal.support.PortalProperties;
import com.sun.net.httpserver.HttpServer;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;

class HttpGatewaySenderTest {

    private HttpServer server;
    private PortalProperties.Notify config;
    private final AtomicInteger status = new AtomicInteger(200);
    private final AtomicReference<String> body = new AtomicReference<>();
    private final AtomicReference<String> authorization = new AtomicReference<>();

    @BeforeEach
    void setUp() throws IOException {
        server = HttpServer.create(new InetSocketAddress("127.0.0.1", 0), 0);
        server.createContext("/gateway", exchange -> {
            body.set(new String(exchange.getRequestBody().readAllBytes(), StandardCharsets.UTF_8));
            authorization.set(exchange.getRequestHeaders().getFirst("Authorization"));
            int code = status.get();
            exchange.sendResponseHeaders(code, -1);
            exchange.close();
        });
        server.start();
        config = new PortalProperties.Notify();
        config.getEmail().setGatewayUrl("http://127.0.0.1:" + server.getAddress().getPort() + "/gateway");
    }

    @AfterEach
    void tearDown() {
        server.stop(0);
    }

    private NotifyTaskEntity task() {
        NotifyTaskEntity task = new NotifyTaskEntity();
        task.setId(42L);
        task.setChannel("EMAIL");
        task.setTitle("标题");
        task.setContent("正文");
        task.setReceiverAddress("alice@example.com");
        task.setParamsJson("{\"name\":\"a\"}");
        task.setIdempotencyKey("key-42");
        return task;
    }

    @Test
    void postsExpectedJsonPayloadAndAccepts2xx() {
        SendResult result = new HttpGatewaySender("EMAIL", config).send(task());
        assertThat(result.ok()).isTrue();
        Map<String, Object> payload = JsonUtils.toMap(body.get());
        assertThat(payload).containsEntry("channel", "EMAIL")
                .containsEntry("to", "alice@example.com")
                .containsEntry("title", "标题")
                .containsEntry("content", "正文")
                .containsEntry("taskId", 42)
                .containsEntry("idempotencyKey", "key-42");
        assertThat(payload.get("params")).isEqualTo(Map.of("name", "a"));
        assertThat(authorization.get()).isNull();
    }

    @Test
    void reportsNon2xxWithoutLeakingUrlOrAddress() {
        status.set(500);
        SendResult result = new HttpGatewaySender("EMAIL", config).send(task());
        assertThat(result.ok()).isFalse();
        assertThat(result.errorCode()).isEqualTo(500);
        assertThat(result.errorMessage()).isEqualTo("HTTP_500");
        assertThat(result.errorMessage()).doesNotContain("/gateway", "alice@example.com");
    }

    @Test
    void reportsUnconfiguredChannel() {
        SendResult result = new HttpGatewaySender("SMS", config).send(task());
        assertThat(result.ok()).isFalse();
        assertThat(result.errorCode()).isEqualTo(27012);
        assertThat(result.errorMessage()).isEqualTo("CHANNEL_NOT_CONFIGURED");
    }
}
