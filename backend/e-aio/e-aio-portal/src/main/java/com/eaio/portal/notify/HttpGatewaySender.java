package com.eaio.portal.notify;

import java.io.IOException;
import java.net.URI;
import java.net.http.HttpClient;
import java.net.http.HttpRequest;
import java.net.http.HttpResponse;
import java.time.Duration;
import java.util.LinkedHashMap;
import java.util.Map;

import com.eaio.common.json.JsonUtils;
import com.eaio.portal.infrastructure.persistence.entity.NotifyTaskEntity;
import com.eaio.portal.support.PortalProperties;

public class HttpGatewaySender implements NotifyChannelSender {

    private final String channel;

    private final PortalProperties.Notify properties;

    private final HttpClient client;

    public HttpGatewaySender(String channel, PortalProperties.Notify properties) {
        this.channel = channel;
        this.properties = properties;
        this.client = HttpClient.newBuilder()
                .connectTimeout(Duration.ofSeconds(3))
                .build();
    }

    @Override
    public String channel() {
        return channel;
    }

    @Override
    public SendResult send(NotifyTaskEntity task) {
        String url = properties.urlFor(channel);
        if (url == null) {
            return SendResult.failure(27012, "CHANNEL_NOT_CONFIGURED");
        }
        Map<String, Object> payload = new LinkedHashMap<>();
        payload.put("channel", channel);
        payload.put("to", task.getReceiverAddress());
        payload.put("title", task.getTitle());
        payload.put("content", task.getContent());
        payload.put("params", task.getParamsJson() == null || task.getParamsJson().isBlank()
                ? Map.of()
                : JsonUtils.toMap(task.getParamsJson()));
        payload.put("taskId", task.getId());
        payload.put("idempotencyKey", task.getIdempotencyKey());
        HttpRequest.Builder builder = HttpRequest.newBuilder(URI.create(url))
                .timeout(Duration.ofMillis(Math.max(1, properties.getTimeoutMs())))
                .header("Content-Type", "application/json")
                .POST(HttpRequest.BodyPublishers.ofString(JsonUtils.toJson(payload)));
        String token = System.getenv("EAIO_PORTAL_NOTIFY_" + channel + "_TOKEN");
        if (token != null && !token.isBlank()) {
            builder.header("Authorization", "Bearer " + token.trim());
        }
        try {
            HttpResponse<String> response = client.send(builder.build(), HttpResponse.BodyHandlers.ofString());
            if (response.statusCode() >= 200 && response.statusCode() < 300) {
                return SendResult.success();
            }
            return SendResult.failure(response.statusCode(), "HTTP_" + response.statusCode());
        } catch (InterruptedException e) {
            Thread.currentThread().interrupt();
            return SendResult.failure(-1, "HTTP_INTERRUPTED");
        } catch (IllegalArgumentException | IOException e) {
            return SendResult.failure(-1, "HTTP_IO_ERROR");
        }
    }
}
