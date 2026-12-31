package com.eaio.portal.message;

import java.time.Instant;

import lombok.Data;

@Data
public class MessagePageRow {

    private Long id;
    private String category;
    private String title;
    private String content;
    private String link;
    private String priority;
    private Long senderId;
    private String senderName;
    private String bizType;
    private Long bizId;
    private Instant publishedAt;
    private Boolean read;
    private Instant readAt;
    private Boolean mentioned;
}
