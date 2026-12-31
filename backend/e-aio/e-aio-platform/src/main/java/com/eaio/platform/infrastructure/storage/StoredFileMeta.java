package com.eaio.platform.infrastructure.storage;

import java.time.Instant;

public record StoredFileMeta(long fileId, String extension, String contentType, Instant createdAt, long size) {
}
