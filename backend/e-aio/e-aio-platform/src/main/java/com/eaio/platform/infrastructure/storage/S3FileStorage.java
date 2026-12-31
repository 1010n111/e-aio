package com.eaio.platform.infrastructure.storage;

import java.io.IOException;
import java.io.InputStream;
import java.security.InvalidKeyException;
import java.security.NoSuchAlgorithmException;
import java.time.Instant;
import java.time.ZoneOffset;
import java.time.format.DateTimeFormatter;
import java.util.Locale;

import io.minio.GetObjectArgs;
import io.minio.GetPresignedObjectUrlArgs;
import io.minio.MinioClient;
import io.minio.PutObjectArgs;
import io.minio.RemoveObjectArgs;
import io.minio.StatObjectArgs;
import io.minio.errors.ErrorResponseException;
import io.minio.errors.MinioException;
import io.minio.http.Method;
import org.springframework.context.annotation.Profile;
import org.springframework.stereotype.Component;

import com.eaio.common.exception.SystemException;
import com.eaio.platform.api.dto.FileUrlDTO;
import com.eaio.platform.domain.file.FileMetaFile;

@Profile("s3")
@Component
public class S3FileStorage implements FileStorage {

    public static final String TYPE = "S3";
    private static final DateTimeFormatter DAY_DIR = DateTimeFormatter.ofPattern("yyyy/MM/dd", Locale.ROOT);
    private static final String FAILURE = "S3 存储操作失败";
    private static final int PART_SIZE = 5 * 1024 * 1024;

    private final MinioClient client;
    private final String bucket;
    private final String prefix;

    public S3FileStorage(MinioClient client, FileStorageConfig.S3Properties properties) {
        this.client = client;
        this.bucket = requireBucket(properties.bucket());
        this.prefix = properties.prefixOrDefault();
    }

    @Override
    public String type() {
        return TYPE;
    }

    @Override
    public String store(InputStream in, StoredFileMeta meta) {
        String key = objectKey(meta);
        String contentType = meta.contentType() == null || meta.contentType().isBlank()
                ? "application/octet-stream" : meta.contentType();
        try {
            client.putObject(PutObjectArgs.builder()
                    .bucket(bucket)
                    .object(key)
                    .stream(in, meta.size() >= 0 ? meta.size() : -1, PART_SIZE)
                    .contentType(contentType)
                    .build());
            return key;
        } catch (MinioException | IOException | NoSuchAlgorithmException | InvalidKeyException e) {
            throw failure(e);
        }
    }

    @Override
    public InputStream open(String storagePath) {
        try {
            return client.getObject(GetObjectArgs.builder().bucket(bucket).object(storagePath).build());
        } catch (MinioException | IOException | NoSuchAlgorithmException | InvalidKeyException e) {
            throw failure(e);
        }
    }

    @Override
    public void delete(String storagePath) {
        try {
            client.removeObject(RemoveObjectArgs.builder().bucket(bucket).object(storagePath).build());
        } catch (MinioException | IOException | NoSuchAlgorithmException | InvalidKeyException e) {
            throw failure(e);
        }
    }

    @Override
    public boolean exists(String storagePath) {
        try {
            client.statObject(StatObjectArgs.builder().bucket(bucket).object(storagePath).build());
            return true;
        } catch (ErrorResponseException e) {
            if (e.response() != null && e.response().code() == 404) {
                return false;
            }
            throw failure(e);
        } catch (MinioException | IOException | NoSuchAlgorithmException | InvalidKeyException e) {
            throw failure(e);
        }
    }

    @Override
    public FileUrlDTO presignGet(FileMetaFile meta, int expireSeconds) {
        int ttl = FilePresignTokenService.normalizeTtl(expireSeconds);
        try {
            String url = client.getPresignedObjectUrl(GetPresignedObjectUrlArgs.builder()
                    .method(Method.GET)
                    .bucket(bucket)
                    .object(meta.getStoragePath())
                    .expiry(ttl)
                    .build());
            return new FileUrlDTO(meta.getId(), url, Instant.now().plusSeconds(ttl), TYPE);
        } catch (MinioException | IOException | NoSuchAlgorithmException | InvalidKeyException e) {
            throw failure(e);
        }
    }

    private String objectKey(StoredFileMeta meta) {
        Instant createdAt = meta.createdAt() == null ? Instant.now() : meta.createdAt();
        String extension = meta.extension() == null || meta.extension().isBlank() ? "" : "." + meta.extension();
        return prefix + "/" + DAY_DIR.format(createdAt.atZone(ZoneOffset.UTC)) + "/" + meta.fileId() + extension;
    }

    private static String requireBucket(String bucket) {
        if (bucket == null || bucket.isBlank()) {
            throw new SystemException("S3 配置缺失：eaio.file.s3.bucket");
        }
        return bucket.trim();
    }

    private static SystemException failure(Exception e) {
        return new SystemException(FAILURE, e);
    }
}
