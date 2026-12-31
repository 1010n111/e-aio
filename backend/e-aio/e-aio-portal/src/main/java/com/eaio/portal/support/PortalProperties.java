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
