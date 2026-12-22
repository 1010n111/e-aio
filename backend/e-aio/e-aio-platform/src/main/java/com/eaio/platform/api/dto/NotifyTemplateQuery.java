package com.eaio.platform.api.dto;

public record NotifyTemplateQuery(
        Integer pageNum,
        Integer pageSize,
        String orderBy,
        String orderDir,
        String templateCode,
        String channel,
        String status) {
}
