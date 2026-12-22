package com.eaio.platform.api.dto;

import java.time.Instant;

public record FileUrlDTO(long fileId, String url, Instant expireAt, String storageType) {
}
