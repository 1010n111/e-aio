package com.eaio.platform.api.dto;

public record FileChunkResult(String uploadId, int received, int chunkTotal) {
}
