package com.eaio.platform.application.file;

import java.io.IOException;
import java.io.InputStream;

import org.springframework.core.io.AbstractResource;

public class FileDownloadResource extends AbstractResource {

    private final String filename;
    private final long contentLength;
    private final InputStream stream;

    public FileDownloadResource(String filename, long contentLength, InputStream stream) {
        this.filename = filename;
        this.contentLength = contentLength;
        this.stream = stream;
    }

    @Override
    public String getDescription() {
        return "文件下载流（filename=" + filename + ", contentLength=" + contentLength + "）";
    }

    @Override
    public InputStream getInputStream() {
        return stream;
    }

    @Override
    public String getFilename() {
        return filename;
    }

    @Override
    public long contentLength() {
        return contentLength;
    }

    @Override
    public boolean exists() {
        return true;
    }

    public void close() throws IOException {
        stream.close();
    }
}
