package com.eaio.platform.api.dto;

import java.time.Instant;

public record NoticeDTO(
        long id,
        String title,
        String content,
        String scopeType,
        String publishStatus,
        Instant publishTime,
        Instant expireTime,
        boolean topFlag,
        boolean read,
        Long publisherId,
        int version) {
}
