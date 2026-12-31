package com.eaio.platform.application;

import java.io.InputStream;
import java.io.SequenceInputStream;
import java.io.IOException;
import java.util.Collections;
import java.security.MessageDigest;
import java.security.NoSuchAlgorithmException;
import java.time.Instant;
import java.util.ArrayList;
import java.util.HexFormat;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.stream.Collectors;

import com.baomidou.mybatisplus.core.metadata.IPage;
import com.eaio.common.api.ErrorCode;
import com.eaio.common.api.PageResult;
import com.eaio.common.exception.BusinessException;
import com.eaio.common.exception.SystemException;
import com.eaio.common.id.IdGenerator;
import com.eaio.platform.api.PlatformErrorCode;
import com.eaio.platform.api.dto.AuditRecord;
import com.eaio.platform.api.dto.FileBindCmd;
import com.eaio.platform.api.dto.FileChunkCmd;
import com.eaio.platform.api.dto.FileChunkResult;
import com.eaio.platform.api.dto.FileDTO;
import com.eaio.platform.api.dto.FileDelCmd;
import com.eaio.platform.api.dto.FileDownloadCmd;
import com.eaio.platform.api.dto.FileMergeCmd;
import com.eaio.platform.api.dto.FileQuery;
import com.eaio.platform.api.dto.FileUploadCmd;
import com.eaio.platform.api.dto.FileUrlDTO;
import com.eaio.platform.api.port.AuditPort;
import com.eaio.platform.application.event.PlatformEventPublisher;
import com.eaio.platform.application.file.AuditFallbackRecorder;
import com.eaio.platform.application.file.FileAccessGuard;
import com.eaio.platform.application.file.FileDownloadResource;
import com.eaio.platform.application.file.FileDtoMapper;
import com.eaio.platform.application.file.FileParams;
import com.eaio.platform.application.file.FileStorageErrorRecorder;
import com.eaio.platform.application.file.SizeLimitedInputStream;
import com.eaio.platform.domain.file.FileBinding;
import com.eaio.platform.domain.file.FileMetaFile;
import com.eaio.platform.domain.file.FileChunk;
import com.eaio.platform.domain.file.FileUploadSession;
import com.eaio.platform.domain.file.FileNames;
import com.eaio.platform.domain.file.FileTypePolicy;
import com.eaio.platform.events.FileDeletedEvent;
import com.eaio.platform.events.FileUploadedEvent;
import com.eaio.platform.infrastructure.persistence.FileStore;
import com.eaio.platform.infrastructure.storage.FilePresignTokenService;
import com.eaio.platform.infrastructure.storage.FileStorage;
import com.eaio.platform.infrastructure.storage.FileStorageConfig;
import com.eaio.platform.infrastructure.storage.LocalFileStorage;
import com.eaio.platform.infrastructure.storage.StoredFileMeta;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.slf4j.MDC;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.beans.factory.ObjectProvider;
import org.springframework.core.io.Resource;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Propagation;
import org.springframework.transaction.annotation.Transactional;

@Service
public class FileAppService {

    public static final String SOURCE_UPLOAD = "UPLOAD";
    static final String SOURCE_EXPORT = "EXPORT";
    static final String SOURCE_IMPORT_ERROR = "IMPORT_ERROR";

    private static final String ACTION_UPLOAD = "UPLOAD";
    private static final String ACTION_DOWNLOAD = "DOWNLOAD";
    private static final String ACTION_DOWNLOAD_DENIED = "DOWNLOAD_DENIED";
    private static final String ACTION_DELETE = "DELETE";
    private static final String ACTION_BIND = "BIND";
    private static final String ACTION_PURGE = "PURGE";

    private static final String RESULT_SUCCESS = "SUCCESS";
    private static final String RESULT_DENIED = "DENIED";
    private static final String RESULT_FAILED = "FAILED";

    private static final String RESOURCE_FILE = "FILE";

    private static final int COPY_BUFFER_SIZE = 8 * 1024;
    private static final int MAX_CHUNK_TOTAL = 10_000;

    private static final Logger log = LoggerFactory.getLogger(FileAppService.class);

    private final FileStore store;
    private final Map<String, FileStorage> storages;
    private final String defaultStorageType;
    private final FileTypePolicy typePolicy;
    private final FileAccessGuard accessGuard;
    private final ObjectProvider<AuditPort> auditPort;
    private final AuditFallbackRecorder auditRecorder;
    private final PlatformEventPublisher publisher;
    private final IdGenerator idGenerator;
    private final LocalFileStorage localFileStorage;
    private final FileDtoMapper dtoMapper;
    private final FileParams fileParams;
    private final FileStorageErrorRecorder storageErrors;

    public FileAppService(FileStore store, List<FileStorage> storages,
            FileStorageConfig.EaioFileProperties storageProperties, FileTypePolicy typePolicy,
            FileAccessGuard accessGuard, ObjectProvider<AuditPort> auditPort, AuditFallbackRecorder auditRecorder,
            PlatformEventPublisher publisher, IdGenerator idGenerator, LocalFileStorage localFileStorage,
            FileDtoMapper dtoMapper) {
        this(store, storages, storageProperties, typePolicy, accessGuard, auditPort, auditRecorder, publisher,
                idGenerator, localFileStorage, dtoMapper, null, null);
    }

    @Autowired
    public FileAppService(FileStore store, List<FileStorage> storages,
            FileStorageConfig.EaioFileProperties storageProperties, FileTypePolicy typePolicy,
            FileAccessGuard accessGuard, ObjectProvider<AuditPort> auditPort, AuditFallbackRecorder auditRecorder,
            PlatformEventPublisher publisher, IdGenerator idGenerator, LocalFileStorage localFileStorage,
            FileDtoMapper dtoMapper, FileParams fileParams, FileStorageErrorRecorder storageErrors) {
        this.store = store;
        this.storages = storages.stream().collect(Collectors.toMap(FileStorage::type, storage -> storage));
        this.defaultStorageType = storageProperties.storageTypeOrDefault();
        this.typePolicy = typePolicy;
        this.accessGuard = accessGuard;
        this.auditPort = auditPort;
        this.auditRecorder = auditRecorder;
        this.publisher = publisher;
        this.idGenerator = idGenerator;
        this.localFileStorage = localFileStorage;
        this.dtoMapper = dtoMapper;
        this.fileParams = fileParams;
        this.storageErrors = storageErrors == null ? new FileStorageErrorRecorder() : storageErrors;
        requireStorage(defaultStorageType);
    }


    @Transactional(propagation = Propagation.REQUIRES_NEW)
    public FileDTO upload(FileUploadCmd cmd) {
        return upload(cmd, SOURCE_UPLOAD);
    }

    @Transactional(propagation = Propagation.REQUIRES_NEW)
    public FileDTO upload(FileUploadCmd cmd, String source) {
        if (source == null || !Set.of(SOURCE_UPLOAD, SOURCE_EXPORT, SOURCE_IMPORT_ERROR).contains(source)) {
            throw new IllegalArgumentException("非法文件来源：" + source);
        }
        String extension = typePolicy.validateUpload(cmd);
        long fileId = idGenerator.nextId();
        Instant now = Instant.now();
        long declaredSize = cmd.size() == null ? FileUploadCmd.SIZE_UNKNOWN : cmd.size();
        StoredFileMeta meta = new StoredFileMeta(fileId, extension, cmd.contentType(), now, declaredSize);
        long maxSizeBytes = typePolicy.maxSizeBytes();
        String storagePath;
        try {
            storagePath = storage().store(new SizeLimitedInputStream(cmd.content(), maxSizeBytes), meta);
        } catch (RuntimeException e) {
            throw storageFailure(null, e);
        }
        long sizeBytes;
        String sha256;
        try {
            sizeBytes = sizeOf(storagePath);
            if (sizeBytes == 0L) {
                throw new BusinessException(PlatformErrorCode.FILE_EMPTY, "上传文件为空（0 字节）");
            }
            if (sizeBytes > maxSizeBytes) {
                throw new BusinessException(PlatformErrorCode.FILE_TOO_LARGE,
                        "文件超过大小上限：" + sizeBytes + " > " + maxSizeBytes);
            }
            sha256 = digestOf(storagePath);
        } catch (RuntimeException e) {
            deleteQuietly(storagePath, e);
            throw storageFailure(storagePath, e);
        }

        Long operatorId = accessGuard.currentOperatorId();
        long orgId = orgIdOrZero();
        FileMetaFile row = new FileMetaFile();
        row.setId(fileId);
        row.setOriginalName(FileNames.normalizedOriginalName(cmd.fileName()));
        row.setExtension(extension.isEmpty() ? null : extension);
        row.setContentType(cmd.contentType());
        row.setSizeBytes(sizeBytes);
        row.setSha256(sha256);
        row.setStorageType(storage().type());
        row.setStoragePath(storagePath);
        row.setUploaderId(operatorId);
        row.setUploaderOrgId(orgId);
        row.setSource(source);
        row.setCreatedAt(now);
        row.setCreatedBy(operatorId);
        row.setVersion(0);
        row.setDeleted(false);
        try {
            store.insert(row);

            if (cmd.bizType() != null && !cmd.bizType().isBlank() && cmd.bizId() != null) {
                bindInternal(fileId, cmd.bizType(), cmd.bizId(), operatorId);
            }

            publisher.publish(new FileUploadedEvent(idGenerator.nextStr(), Instant.now(), fileId, cmd.bizType(),
                    cmd.bizId(), sizeBytes, sha256, operatorId, orgId));
        } catch (RuntimeException e) {
            deleteQuietly(storagePath, e);
            throw e;
        }
        recordAudit(new AuditRecord(ACTION_UPLOAD, RESOURCE_FILE, fileId, cmd.bizType(), cmd.bizId(),
                operatorId, orgId, RESULT_SUCCESS, sizeBytes, sha256, MDC.get("traceId")));
        log.info("文件上传成功：fileId={} name={} size={} sha256={} storageType={}",
                fileId, row.getOriginalName(), sizeBytes, sha256, row.getStorageType());
        return toDto(row, null);
    }

    @Transactional(propagation = Propagation.REQUIRES_NEW)
    public FileChunkResult uploadChunk(FileChunkCmd cmd) {
        validateUploadId(cmd.uploadId());
        if (cmd.content() == null || cmd.chunkSha256() == null) {
            throw chunkInvalid("分片内容与 chunkSha256 必填");
        }
        Instant now = Instant.now();
        FileUploadSession session = store.sessionByUploadId(cmd.uploadId());
        if (session == null) {
            session = createSession(cmd, now);
        } else {
            requireSessionOwner(session);
            ensureSessionOpen(session, now);
            validateSessionShape(session, cmd);
        }
        if (cmd.chunkIndex() < 0 || cmd.chunkIndex() >= session.getChunkTotal()) {
            throw chunkInvalid("chunkIndex 超出范围：" + cmd.chunkIndex());
        }
        String expectedChunkHash = normalizeSha256(cmd.chunkSha256(), "chunkSha256");
        String path;
        try {
            path = localFileStorage.storeChunk(
                    new SizeLimitedInputStream(cmd.content(), session.getChunkSize()),
                    session.getUploadId(), cmd.chunkIndex());
        } catch (BusinessException e) {
            if (e.getCode() == PlatformErrorCode.FILE_TOO_LARGE.getCode()) {
                throw chunkInvalid("分片大小超过上限：" + session.getChunkSize());
            }
            throw e;
        }
        long actualSize;
        String actualHash;
        try (InputStream in = localFileStorage.openChunk(session.getUploadId(), cmd.chunkIndex())) {
            DigestAndSize digest = digestAndSize(in);
            actualSize = digest.size();
            actualHash = digest.sha256();
        } catch (IOException e) {
            localFileStorage.deleteChunk(session.getUploadId(), cmd.chunkIndex());
            throw storageError(new BusinessException(PlatformErrorCode.FILE_STORAGE_ERROR.getCode(), "分片读取失败", e));
        }
        if (actualSize == 0 || actualSize > session.getChunkSize()
                || (cmd.chunkIndex() < session.getChunkTotal() - 1 && actualSize != session.getChunkSize())
                || !expectedChunkHash.equals(actualHash)) {
            localFileStorage.deleteChunk(session.getUploadId(), cmd.chunkIndex());
            throw chunkInvalid("分片大小或摘要不匹配：chunkIndex=" + cmd.chunkIndex());
        }
        FileChunk chunk = new FileChunk();
        chunk.setId(idGenerator.nextId());
        chunk.setSessionId(session.getId());
        chunk.setChunkIndex(cmd.chunkIndex());
        chunk.setChunkSize((int) actualSize);
        chunk.setSha256(actualHash);
        chunk.setStoragePath(path);
        chunk.setCreatedAt(now);
        chunk.setCreatedBy(accessGuard.currentOperatorId());
        store.upsertChunk(chunk);
        return new FileChunkResult(session.getUploadId(), store.countChunks(session.getId()), session.getChunkTotal());
    }

    @Transactional(propagation = Propagation.REQUIRES_NEW)
    public FileDTO mergeChunks(FileMergeCmd cmd) {
        validateUploadId(cmd.uploadId());
        Instant now = Instant.now();
        FileUploadSession session = store.sessionByUploadId(cmd.uploadId());
        if (session == null) {
            throw sessionMissing(cmd.uploadId());
        }
        requireSessionOwner(session);
        if ("DONE".equals(session.getStatus())) {
            return toDto(requireRow(session.getFileId()), null);
        }
        ensureSessionOpen(session, now);
        if (store.claimMerge(session, now) == 0) {
            FileUploadSession current = store.sessionByUploadId(cmd.uploadId());
            if (current != null && "DONE".equals(current.getStatus())) {
                return toDto(requireRow(current.getFileId()), null);
            }
            throw sessionMissing(cmd.uploadId());
        }
        List<FileChunk> chunks = store.chunksFor(session.getId());
        List<Integer> missing = missingIndexes(session, chunks);
        if (!missing.isEmpty()) {
            store.reopenMerge(session, now);
            throw chunkInvalid("缺少分片：" + missing);
        }
        long total = chunks.stream().mapToLong(chunk -> chunk.getChunkSize()).sum();
        if (total != session.getExpectedSize()) {
            store.reopenMerge(session, now);
            throw chunkInvalid("分片总大小不匹配：" + total + " != " + session.getExpectedSize());
        }
        long fileId = idGenerator.nextId();
        String extension = session.getExtension() == null ? "" : session.getExtension();
        String storagePath = null;
        try {
            List<InputStream> streams = new java.util.ArrayList<>(chunks.size());
            for (FileChunk chunk : chunks) {
                streams.add(localFileStorage.openChunk(session.getUploadId(), chunk.getChunkIndex()));
            }
            try (SequenceInputStream in = new SequenceInputStream(Collections.enumeration(streams))) {
                storagePath = storage().store(new SizeLimitedInputStream(in, session.getExpectedSize()),
                        new StoredFileMeta(fileId, extension, null, now, session.getExpectedSize()));
            }
            DigestAndSize digest = digestOfWithSize(storagePath);
            if (digest.size() != session.getExpectedSize()
                    || (session.getSha256() != null && !session.getSha256().equalsIgnoreCase(digest.sha256()))) {
                store.reopenMerge(session, now);
                throw chunkInvalid("合并文件摘要或大小不匹配");
            }
            Long operatorId = session.getCreatedBy();
            FileMetaFile row = new FileMetaFile();
            row.setId(fileId);
            row.setOriginalName(session.getFileName());
            row.setExtension(extension.isEmpty() ? null : extension);
            row.setSizeBytes(digest.size());
            row.setSha256(digest.sha256());
            row.setStorageType(storage().type());
            row.setStoragePath(storagePath);
            row.setUploaderId(operatorId);
            row.setUploaderOrgId(orgIdOrZero());
            row.setSource("CHUNK");
            row.setCreatedAt(now);
            row.setCreatedBy(operatorId);
            row.setVersion(0);
            row.setDeleted(false);
            store.insert(row);
            if (cmd.bizType() != null && !cmd.bizType().isBlank() && cmd.bizId() != null) {
                bindInternal(fileId, cmd.bizType(), cmd.bizId(), operatorId);
            }
            publisher.publish(new FileUploadedEvent(idGenerator.nextStr(), Instant.now(), fileId, cmd.bizType(),
                    cmd.bizId(), digest.size(), digest.sha256(), operatorId, row.getUploaderOrgId()));
            if (store.markSessionDone(session, fileId, now) == 0) {
                throw new BusinessException(ErrorCode.DATA_CONFLICT,
                        "分片会话状态已变化，合并结果未提交：uploadId=" + cmd.uploadId());
            }
            for (FileChunk chunk : chunks) {
                localFileStorage.deleteChunk(session.getUploadId(), chunk.getChunkIndex());
            }
            store.deleteChunks(session.getId());
            recordAudit(new AuditRecord(ACTION_UPLOAD, RESOURCE_FILE, fileId, cmd.bizType(), cmd.bizId(),
                    operatorId, row.getUploaderOrgId(), RESULT_SUCCESS, digest.size(), digest.sha256(),
                    MDC.get("traceId")));
            return toDto(row, null);
        } catch (IOException e) {
            store.reopenMerge(session, now);
            BusinessException failure = storageError(new BusinessException(PlatformErrorCode.FILE_STORAGE_ERROR.getCode(),
                    "合并分片时读取文件失败", e));
            if (storagePath != null) {
                deleteQuietly(storagePath, failure);
            }
            throw failure;
        } catch (BusinessException e) {
            store.reopenMerge(session, now);
            if (storagePath != null) {
                deleteQuietly(storagePath, e);
            }
            if (e.getCode() == PlatformErrorCode.FILE_TOO_LARGE.getCode()) {
                throw chunkInvalid("合并文件超过会话大小：" + session.getExpectedSize());
            }
            throw e;
        } catch (RuntimeException e) {
            store.reopenMerge(session, now);
            if (storagePath != null) {
                deleteQuietly(storagePath, e);
            }
            throw e;
        }
    }

    private FileUploadSession createSession(FileChunkCmd cmd, Instant now) {
        if (cmd.fileName() == null || cmd.expectedSize() == null
                || cmd.chunkTotal() == null || cmd.chunkSize() == null) {
            throw chunkInvalid("首片必须携带 fileName、expectedSize、chunkTotal、chunkSize");
        }
        long expected = cmd.expectedSize();
        int total = cmd.chunkTotal();
        int size = cmd.chunkSize();
        long requiredTotal = expected > 0 && size > 0 ? (expected - 1) / size + 1 : 0;
        if (expected <= 0 || total <= 0 || total > MAX_CHUNK_TOTAL || size <= 0
                || total != requiredTotal) {
            throw chunkInvalid("会话分片参数不合法");
        }
        String extension = typePolicy.validateUpload(new FileUploadCmd(cmd.fileName(), null,
                FileUploadCmd.SIZE_UNKNOWN,
                InputStream.nullInputStream(), null, null));
        FileUploadSession session = new FileUploadSession();
        session.setId(idGenerator.nextId());
        session.setUploadId(cmd.uploadId());
        session.setFileName(FileNames.normalizedOriginalName(cmd.fileName()));
        session.setExtension(extension.isEmpty() ? null : extension);
        session.setExpectedSize(expected);
        session.setChunkSize(size);
        session.setChunkTotal(total);
        session.setSha256(cmd.fileSha256() == null ? null : normalizeSha256(cmd.fileSha256(), "fileSha256"));
        session.setStorageType(storage().type());
        session.setStatus("OPEN");
        session.setExpireTime(now.plus(java.time.Duration.ofHours(fileParams == null ? 24 : fileParams.sessionTtlHours())));
        session.setCreatedAt(now);
        session.setCreatedBy(accessGuard.currentOperatorId());
        session.setVersion(0);
        store.insertSession(session);
        return session;
    }

    private void validateSessionShape(FileUploadSession session, FileChunkCmd cmd) {
        if (cmd.chunkTotal() != null && !cmd.chunkTotal().equals(session.getChunkTotal())
                || cmd.chunkSize() != null && !cmd.chunkSize().equals(session.getChunkSize())) {
            throw chunkInvalid("分片参数与会话不一致");
        }
    }

    private void ensureSessionOpen(FileUploadSession session, Instant now) {
        if (!"OPEN".equals(session.getStatus())
                || session.getExpireTime() == null || !now.isBefore(session.getExpireTime())) {
            if (!"DONE".equals(session.getStatus())) {
                store.expireSession(session, now);
            }
            throw sessionMissing(session.getUploadId());
        }
    }

    private void requireSessionOwner(FileUploadSession session) {
        Long owner = session.getCreatedBy();
        Long current = accessGuard.currentOperatorId();
        if (owner == null || current == null || !owner.equals(current)) {
            throw sessionMissing(session.getUploadId());
        }
    }

    private static List<Integer> missingIndexes(FileUploadSession session, List<FileChunk> chunks) {
        Set<Integer> found = chunks.stream().map(FileChunk::getChunkIndex).collect(Collectors.toSet());
        List<Integer> missing = new ArrayList<>();
        for (int i = 0; i < session.getChunkTotal(); i++) {
            if (!found.contains(i)) {
                missing.add(i);
            }
        }
        return missing;
    }

    private static void validateUploadId(String uploadId) {
        if (uploadId == null || !uploadId.matches("[A-Za-z0-9-]{1,64}")) {
            throw chunkInvalid("uploadId 非法");
        }
    }

    private static String normalizeSha256(String value, String field) {
        String normalized = value == null ? "" : value.trim().toLowerCase(java.util.Locale.ROOT);
        if (!normalized.matches("[0-9a-f]{64}")) {
            throw chunkInvalid(field + " 必须是 64 位 SHA-256");
        }
        return normalized;
    }

    private static BusinessException chunkInvalid(String message) {
        return new BusinessException(PlatformErrorCode.FILE_CHUNK_INVALID, message);
    }

    private static BusinessException sessionMissing(String uploadId) {
        return new BusinessException(PlatformErrorCode.FILE_SESSION_NOT_FOUND,
                "分片上传会话不存在或已过期：" + uploadId);
    }

    private DigestAndSize digestOfWithSize(String storagePath) {
        try (InputStream in = storage().open(storagePath)) {
            return digestAndSize(in);
        } catch (IOException e) {
            throw storageError(new BusinessException(PlatformErrorCode.FILE_STORAGE_ERROR.getCode(),
                    "文件存储读写失败：" + storagePath, e));
        }
    }

    private static DigestAndSize digestAndSize(InputStream in) throws IOException {
        try {
            MessageDigest digest = MessageDigest.getInstance("SHA-256");
            byte[] buffer = new byte[COPY_BUFFER_SIZE];
            long size = 0L;
            int read;
            while ((read = in.read(buffer)) > 0) {
                size += read;
                digest.update(buffer, 0, read);
            }
            return new DigestAndSize(size, HexFormat.of().formatHex(digest.digest()));
        } catch (NoSuchAlgorithmException e) {
            throw new SystemException("SHA-256 不可用", e);
        }
    }

    private record DigestAndSize(long size, String sha256) {
    }


    public FileDTO getMeta(long fileId) {
        return toDto(requireRow(fileId), null);
    }

    public PageResult<FileDTO> page(FileQuery query) {
        IPage<FileMetaFile> page = store.page(query);
        List<FileDTO> records = new ArrayList<>(page.getRecords().size());
        for (FileMetaFile row : page.getRecords()) {
            records.add(toDto(row, null));
        }
        return PageResult.from(page.getCurrent(), page.getSize(), page.getTotal(), records);
    }

    public Resource download(FileDownloadCmd cmd) {
        FileMetaFile row = requireRow(cmd.fileId());
        InputStream stream;
        try {
            stream = storageOf(row).open(row.getStoragePath());
        } catch (RuntimeException e) {
            throw storageFailure(row.getStoragePath(), e);
        }
        return new FileDownloadResource(row.getOriginalName(), row.getSizeBytes() == null ? 0L : row.getSizeBytes(),
                stream);
    }

    public FileUrlDTO getUrl(long fileId, int expireSeconds) {
        FileMetaFile row = requireRow(fileId);
        try {
            return storageOf(row).presignGet(row, expireSeconds);
        } catch (RuntimeException e) {
            throw storageFailure(row.getStoragePath(), e);
        }
    }


    @Transactional
    public void del(long fileId) {
        FileMetaFile row = requireRow(fileId);
        softDelete(row, accessGuard.currentOperatorId());
    }

    @Transactional
    public void del(FileDelCmd cmd) {
        FileMetaFile row = requireRow(cmd.fileId());
        if (row.getVersion() == null || !row.getVersion().equals(cmd.version())) {
            throw new BusinessException(ErrorCode.DATA_CONFLICT,
                    "文件已被他人修改（version 过期）：fileId=" + cmd.fileId()
                            + "，当前 version=" + row.getVersion() + "，请求 version=" + cmd.version());
        }
        softDelete(row, accessGuard.currentOperatorId());
    }

    @Transactional
    public void bind(FileBindCmd cmd) {
        Set<Long> fileIds = new LinkedHashSet<>(cmd.fileIds());
        requireRows(fileIds);
        Long operatorId = accessGuard.currentOperatorId();
        int added = 0;
        for (Long fileId : fileIds) {
            if (bindInternal(fileId, cmd.bizType(), cmd.bizId(), operatorId)) {
                added++;
            }
        }
        recordAudit(new AuditRecord(ACTION_BIND, RESOURCE_FILE, null, cmd.bizType(), cmd.bizId(), operatorId,
                orgIdOrZero(), RESULT_SUCCESS, null, null, MDC.get("traceId")));
        log.info("文件绑定完成：bizType={} bizId={} 请求={} 新增={}（其余早已绑定，幂等）",
                cmd.bizType(), cmd.bizId(), fileIds.size(), added);
    }


    public void requireVisible(long fileId) {
        FileMetaFile row = requireRow(fileId);
        if (accessGuard.canSee(row, FileParams.PERMISSION_DOWNLOAD)) {
            return;
        }
        recordAudit(new AuditRecord(ACTION_DOWNLOAD_DENIED, RESOURCE_FILE, fileId, null, null,
                accessGuard.currentOperatorId(), orgIdOrZero(), RESULT_DENIED, row.getSizeBytes(),
                row.getSha256(), MDC.get("traceId")));
        throw new BusinessException(PlatformErrorCode.FILE_ACCESS_DENIED, "无权访问该文件：fileId=" + fileId);
    }

    public void auditDownload(FileDownloadCmd cmd) {
        FileMetaFile row = requireRow(cmd.fileId());
        Long operatorId = cmd.operatorId() == null ? accessGuard.currentOperatorId() : cmd.operatorId();
        recordAudit(new AuditRecord(ACTION_DOWNLOAD, RESOURCE_FILE, cmd.fileId(), null, null, operatorId,
                orgIdOrZero(), RESULT_SUCCESS, row.getSizeBytes(), row.getSha256(), MDC.get("traceId")));
    }

    public void purgeContent(FileMetaFile row) {
        try {
            storageOf(row).delete(row.getStoragePath());
            recordAudit(new AuditRecord(ACTION_PURGE, RESOURCE_FILE, row.getId(), null, null, null, null,
                    RESULT_SUCCESS, row.getSizeBytes(), row.getSha256(), MDC.get("traceId")));
        } catch (RuntimeException e) {
            recordAudit(new AuditRecord(ACTION_PURGE, RESOURCE_FILE, row.getId(), null, null, null, null,
                    RESULT_FAILED, row.getSizeBytes(), row.getSha256(), MDC.get("traceId")));
            throw e;
        }
    }

    public long auditFallbackCount() {
        return auditRecorder.fallbackCount();
    }

    public void requireValidPresign(long fileId, String exp, String sig) {
        if (localFileStorage.verifyPresign(fileId, exp, sig)
                != FilePresignTokenService.PresignVerification.VALID) {
            throw FilePresignTokenService.invalidSignature();
        }
    }


    private boolean bindInternal(long fileId, String bizType, long bizId, Long operatorId) {
        FileBinding binding = new FileBinding();
        binding.setId(idGenerator.nextId());
        binding.setFileId(fileId);
        binding.setBizType(bizType.trim());
        binding.setBizId(bizId);
        binding.setCreatedAt(Instant.now());
        binding.setCreatedBy(operatorId);
        return store.bindIfAbsent(binding);
    }

    private void softDelete(FileMetaFile row, Long operatorId) {
        if (!softDeleteRow(row, operatorId, Instant.now())) {
            throw new BusinessException(ErrorCode.DATA_CONFLICT,
                    "文件已被他人修改（version 过期）：fileId=" + row.getId());
        }
    }

    @Transactional
    public boolean softDeleteOrphan(FileMetaFile row, Instant deletedAt) {
        return softDeleteRow(row, null, deletedAt);
    }

    private boolean softDeleteRow(FileMetaFile row, Long operatorId, Instant deletedAt) {
        row.setUpdatedAt(deletedAt);
        row.setUpdatedBy(operatorId);
        if (store.softDelete(row) == 0) {
            return false;
        }
        publisher.publish(new FileDeletedEvent(idGenerator.nextStr(), Instant.now(), row.getId(), operatorId));
        recordAudit(new AuditRecord(ACTION_DELETE, RESOURCE_FILE, row.getId(), null, null, operatorId,
                orgIdOrZero(), RESULT_SUCCESS, row.getSizeBytes(), row.getSha256(), MDC.get("traceId")));
        log.info("文件已逻辑删除：fileId={}（物理清理由 platform.file.orphan.clean 按 purge-days 执行）",
                row.getId());
        return true;
    }

    private FileMetaFile requireRow(long fileId) {
        FileMetaFile row = store.rowById(fileId);
        if (row == null) {
            throw new BusinessException(PlatformErrorCode.FILE_NOT_FOUND, "文件不存在或已删除：fileId=" + fileId);
        }
        return row;
    }

    private void requireRows(Set<Long> fileIds) {
        List<FileMetaFile> rows = store.rowsByIds(fileIds);
        if (rows.size() == fileIds.size()) {
            return;
        }
        Set<Long> found = new LinkedHashSet<>();
        for (FileMetaFile row : rows) {
            found.add(row.getId());
        }
        Set<Long> missing = new LinkedHashSet<>(fileIds);
        missing.removeAll(found);
        throw new BusinessException(PlatformErrorCode.FILE_NOT_FOUND, "文件不存在或已删除：fileId=" + missing);
    }

    private FileStorage storage() {
        return requireStorage(defaultStorageType);
    }

    private FileStorage storageOf(FileMetaFile row) {
        String type = row.getStorageType() == null ? defaultStorageType : row.getStorageType();
        try {
            return requireStorage(type);
        } catch (SystemException e) {
            throw new BusinessException(PlatformErrorCode.FILE_STORAGE_ERROR,
                    "文件存储读写失败：storageType=" + type + " 没有对应的适配器");
        }
    }

    private FileStorage requireStorage(String storageType) {
        FileStorage storage = storages.get(storageType);
        if (storage == null) {
            throw new SystemException("未登记的文件存储适配器：storageType=" + storageType
                    + "（已登记：" + storages.keySet() + "）");
        }
        return storage;
    }

    private long sizeOf(String storagePath) {
        try (InputStream in = storage().open(storagePath)) {
            long total = 0L;
            byte[] buffer = new byte[COPY_BUFFER_SIZE];
            int read;
            while ((read = in.read(buffer)) > 0) {
                total += read;
            }
            return total;
        } catch (java.io.IOException e) {
            throw new BusinessException(PlatformErrorCode.FILE_STORAGE_ERROR, "文件存储读写失败：" + storagePath);
        }
    }

    private String digestOf(String storagePath) {
        try (InputStream in = storage().open(storagePath)) {
            MessageDigest digest = MessageDigest.getInstance("SHA-256");
            byte[] buffer = new byte[COPY_BUFFER_SIZE];
            int read;
            while ((read = in.read(buffer)) > 0) {
                digest.update(buffer, 0, read);
            }
            return HexFormat.of().formatHex(digest.digest());
        } catch (java.io.IOException e) {
            throw new BusinessException(PlatformErrorCode.FILE_STORAGE_ERROR, "文件存储读写失败：" + storagePath);
        } catch (NoSuchAlgorithmException e) {
            throw new SystemException("SHA-256 不可用（JDK 算法被裁剪？）", e);
        }
    }

    private RuntimeException storageFailure(String storagePath, RuntimeException cause) {
        if (cause instanceof BusinessException) {
            return ((BusinessException) cause).getCode() == PlatformErrorCode.FILE_STORAGE_ERROR.getCode()
                    ? storageError(cause) : cause;
        }
        String suffix = storagePath == null ? "" : "：" + storagePath;
        return storageError(new BusinessException(PlatformErrorCode.FILE_STORAGE_ERROR.getCode(),
                "文件存储读写失败" + suffix, cause));
    }

    private <T extends RuntimeException> T storageError(T error) {
        storageErrors.record();
        return error;
    }

    private void deleteQuietly(String storagePath, RuntimeException cause) {
        try {
            storage().delete(storagePath);
        } catch (RuntimeException cleanupFailure) {
            cause.addSuppressed(cleanupFailure);
            log.error("清理临时文件失败（盘上会留下孤儿，等待孤儿清理）：storagePath={}", storagePath, cleanupFailure);
        }
    }

    private long orgIdOrZero() {
        Long orgId = accessGuard.currentOrgId();
        return orgId == null ? 0L : orgId;
    }

    private void recordAudit(AuditRecord record) {
        auditRecorder.record(auditPort.getIfAvailable(), record);
    }

    private FileDTO toDto(FileMetaFile row, String url) {
        return dtoMapper.toDto(row, url);
    }
}
