package com.eaio.oa.support;

import org.springframework.boot.context.properties.ConfigurationProperties;
import org.springframework.stereotype.Component;

import lombok.Data;

@Data
@Component
@ConfigurationProperties(prefix = "eaio.oa")
public class OaProperties {

    private Todo todo = new Todo();
    private Schedule schedule = new Schedule();
    private Doc doc = new Doc();
    private Kb kb = new Kb();
    private Chat chat = new Chat();
    private Outbox outbox = new Outbox();

    @Data
    public static class Todo {
        private int approvalPreviewLimit = 20;
        private int retentionDays = 90;
    }

    @Data
    public static class Schedule {
        private int defaultReminderMinutes = 15;
    }

    @Data
    public static class Doc {
        private int maxVersions = 50;
        private int maxFileSizeMb = 50;
        private String allowedExtensions = "pdf,doc,docx,xls,xlsx,ppt,pptx,txt,md,png,jpg,jpeg,zip";
    }

    @Data
    public static class Kb {
        private int searchMaxResults = 50;
    }

    @Data
    public static class Chat {
        private int maxMessageLength = 2000;
        private int retentionDays = 730;
    }

    @Data
    public static class Outbox {
        private int relayIntervalSeconds = 10;
        private int maxAttempts = 5;
    }
}
