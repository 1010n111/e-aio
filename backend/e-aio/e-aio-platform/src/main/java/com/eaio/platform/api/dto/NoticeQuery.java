package com.eaio.platform.api.dto;

public record NoticeQuery(
        Integer pageNum,
        Integer pageSize,
        String orderBy,
        String orderDir,
        String title,
        String publishStatus,
        String scopeType) {
}
