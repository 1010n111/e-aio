package com.eaio.platform.api.dto;

import java.io.InputStream;

public record FileChunkCmd(
        String uploadId,
        int chunkIndex,
        Integer chunkTotal,
        Integer chunkSize,
        String chunkSha256,
        String fileName,
        Long expectedSize,
        String fileSha256,
        InputStream content) {
}
