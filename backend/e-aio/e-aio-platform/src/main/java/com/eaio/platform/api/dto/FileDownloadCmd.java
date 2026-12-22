package com.eaio.platform.api.dto;

public record FileDownloadCmd(long fileId, Long operatorId, boolean inline) {

    public static FileDownloadCmd attachment(long fileId, Long operatorId) {
        return new FileDownloadCmd(fileId, operatorId, false);
    }
}
