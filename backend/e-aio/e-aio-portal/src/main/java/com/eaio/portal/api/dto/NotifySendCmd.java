package com.eaio.portal.api.dto;

import java.util.List;
import java.util.Map;

public record NotifySendCmd(
        String category,
        String channel,
        String templateCode,
        String title,
        String content,
        Map<String, String> params,
        List<Long> userIds,
        List<Long> mentionedUserIds,
        String receiverAddress,
        String bizType,
        Long bizId,
        String link,
        String priority,
        String idempotencyKey,
        String sourceEventId) {
}
