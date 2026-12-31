package com.eaio.portal.support;

import java.util.List;

import lombok.Data;
import org.springframework.boot.context.properties.ConfigurationProperties;
import org.springframework.stereotype.Component;

@Data
@Component
@ConfigurationProperties(prefix = "eaio.portal")
public class PortalProperties {

    private Notify notify = new Notify();
    private Preference preference = new Preference();
    private QuickEntry quickEntry = new QuickEntry();
    private Workbench workbench = new Workbench();

    @Data
    public static class Notify {
        private List<String> channels = List.of("SITE", "EMAIL", "SMS", "WECOM", "DINGTALK");
        private int maxAttempts = 3;
        private int retryIntervalSeconds = 30;
        private int timeoutMs = 5000;
        private int maxRecipientsPerSend = 500;
        private ChannelConfig email = new ChannelConfig();
        private ChannelConfig sms = new ChannelConfig();
        private ChannelConfig wecom = new ChannelConfig();
        private ChannelConfig dingtalk = new ChannelConfig();

        public boolean enabled(String channel) {
            return channels != null && channels.stream()
                    .anyMatch(item -> item != null && channel.equalsIgnoreCase(item.trim()));
        }

        public String urlFor(String channel) {
            ChannelConfig config = switch (channel) {
                case "EMAIL" -> email;
                case "SMS" -> sms;
                case "WECOM" -> wecom;
                case "DINGTALK" -> dingtalk;
                default -> null;
            };
            if (config == null) {
                return null;
            }
            String gateway = config.getGatewayUrl();
            String webhook = config.getWebhookUrl();
            if (gateway != null && !gateway.isBlank()) {
                return gateway.trim();
            }
            return webhook == null || webhook.isBlank() ? null : webhook.trim();
        }
    }

    @Data
    public static class ChannelConfig {
        private String gatewayUrl;
        private String webhookUrl;
    }

    @Data
    public static class Preference {
        private List<String> allowedKeys = List.of(
                "theme", "language", "sidebarCollapsed", "messagePageSize", "messagePollSeconds", "notifyChannels");
    }

    @Data
    public static class QuickEntry {
        private int maxCount = 12;
    }

    @Data
    public static class Workbench {
        private int todoPreviewLimit = 10;
        private int noticePreviewLimit = 5;
        private int messagePreviewLimit = 5;
    }
}
