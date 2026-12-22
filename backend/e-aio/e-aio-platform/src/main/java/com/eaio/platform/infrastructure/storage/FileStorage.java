package com.eaio.platform.infrastructure.storage;

import java.io.InputStream;

import com.eaio.platform.api.dto.FileUrlDTO;
import com.eaio.platform.domain.file.FileMetaFile;

public interface FileStorage {

    String type();

    String store(InputStream in, StoredFileMeta meta);

    InputStream open(String storagePath);

    void delete(String storagePath);

    boolean exists(String storagePath);

    FileUrlDTO presignGet(FileMetaFile meta, int expireSeconds);
}
