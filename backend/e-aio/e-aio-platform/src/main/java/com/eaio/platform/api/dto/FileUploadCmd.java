package com.eaio.platform.api.dto;

import java.io.InputStream;

import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotNull;

public record FileUploadCmd(
        @NotBlank String fileName,
        String contentType,
        @NotNull Long size,
        @NotNull InputStream content,
        String bizType,
        Long bizId) {

    public static final long SIZE_UNKNOWN = -1L;
}
