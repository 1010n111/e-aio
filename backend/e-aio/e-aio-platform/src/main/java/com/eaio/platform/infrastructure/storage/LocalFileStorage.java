package com.eaio.platform.infrastructure.storage;

import java.io.IOException;
import java.io.InputStream;
import java.nio.file.Files;
import java.nio.file.NoSuchFileException;
import java.nio.file.Path;
import java.nio.file.StandardCopyOption;
import java.time.Instant;
import java.time.ZoneOffset;
import java.time.format.DateTimeFormatter;
import java.util.Locale;

import com.eaio.common.exception.SystemException;
import com.eaio.platform.api.dto.FileUrlDTO;
import com.eaio.platform.domain.file.FileMetaFile;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.context.ApplicationContext;
import org.springframework.stereotype.Component;

@Component
public class LocalFileStorage implements FileStorage {

    public static final String TYPE = "LOCAL";

    private static final DateTimeFormatter DAY_DIR = DateTimeFormatter.ofPattern("yyyy/MM/dd", Locale.ROOT);

    private static final int BUCKET_COUNT = 100;

    private static final String DEFAULT_CONTEXT_PATH = "/api";

    private static final Logger log = LoggerFactory.getLogger(LocalFileStorage.class);

    private final FileStorageLocation location;
    private final FilePresignTokenService presignTokens;
    private final String contextPath;

    public LocalFileStorage(FileStorageLocation location, FilePresignTokenService presignTokens,
            ApplicationContext applicationContext) {
        this.location = location;
        this.presignTokens = presignTokens;
        this.contextPath = resolveContextPath(applicationContext);
        prepareRoot();
    }

    @Override
    public String type() {
        return TYPE;
    }

    @Override
    public String store(InputStream in, StoredFileMeta meta) {
        String relative = relativePath(meta);
        Path target = resolveInsideRoot(relative);
        createDirectories(target.getParent());
        try {
            Files.copy(in, target);
            if (!Files.isRegularFile(target)) {
                throw new SystemException("文件落盘后不可读（存储故障）：" + relative);
            }
        } catch (IOException e) {
            deleteQuietly(target);
            throw new SystemException("文件落盘失败：" + relative, e);
        } catch (RuntimeException e) {
            deleteQuietly(target);
            throw e;
        }
        return relative;
    }

    @Override
    public InputStream open(String storagePath) {
        try {
            return Files.newInputStream(resolveInsideRoot(requireRelative(storagePath)));
        } catch (IOException e) {
            throw new SystemException("文件读取失败：" + storagePath, e);
        }
    }

    @Override
    public void delete(String storagePath) {
        if (storagePath == null || storagePath.isBlank()) {
            return;
        }
        Path path = resolveInsideRoot(storagePath);
        try {
            Files.deleteIfExists(path);
        } catch (IOException e) {
            throw new SystemException("删除存储文件失败：" + storagePath, e);
        }
    }

    @Override
    public boolean exists(String storagePath) {
        if (storagePath == null || storagePath.isBlank()) {
            return false;
        }
        try {
            return Files.isRegularFile(resolveInsideRoot(storagePath));
        } catch (SystemException e) {
            log.warn("忽略越界的存储路径（疑似篡改）：storagePath={}", storagePath);
            return false;
        }
    }

    public String storeChunk(InputStream in, String uploadId, int chunkIndex) {
        Path target = resolveChunk(uploadId, chunkIndex);
        Path temp = target.resolveSibling(target.getFileName() + ".tmp-" + java.util.UUID.randomUUID());
        createDirectories(target.getParent());
        try {
            Files.copy(in, temp);
            try {
                Files.move(temp, target, StandardCopyOption.ATOMIC_MOVE, StandardCopyOption.REPLACE_EXISTING);
            } catch (java.nio.file.AtomicMoveNotSupportedException e) {
                Files.move(temp, target, StandardCopyOption.REPLACE_EXISTING);
            }
            return root().relativize(target).toString().replace('\\', '/');
        } catch (IOException e) {
            deleteQuietly(temp);
            throw new SystemException("分片落盘失败：" + uploadId + "/" + chunkIndex, e);
        } catch (RuntimeException e) {
            deleteQuietly(temp);
            throw e;
        }
    }

    public InputStream openChunk(String uploadId, int chunkIndex) {
        try {
            return Files.newInputStream(resolveChunk(uploadId, chunkIndex));
        } catch (IOException e) {
            throw new SystemException("分片读取失败：" + uploadId + "/" + chunkIndex, e);
        }
    }

    public void deleteChunk(String uploadId, int chunkIndex) {
        deleteQuietly(resolveChunk(uploadId, chunkIndex));
    }

    public void deleteChunkDirectory(String uploadId) {
        Path dir = resolveChunkDirectory(uploadId);
        if (!Files.isDirectory(dir)) {
            return;
        }
        try (var paths = Files.list(dir)) {
            paths.forEach(this::deleteQuietly);
        } catch (IOException e) {
            throw new SystemException("删除分片目录失败：" + uploadId, e);
        }
        try {
            Files.deleteIfExists(dir);
        } catch (IOException e) {
            throw new SystemException("删除分片目录失败：" + uploadId, e);
        }
    }

    public Path root() {
        return location.root();
    }

    @Override
    public FileUrlDTO presignGet(FileMetaFile meta, int expireSeconds) {
        int ttl = FilePresignTokenService.normalizeTtl(expireSeconds);
        FilePresignTokenService.PresignedToken token = presignTokens.sign(meta.getId(), ttl);
        String url = contextPath + "/platform/file/Download?fileId=" + meta.getId()
                + "&exp=" + token.exp() + "&sig=" + token.sig();
        return new FileUrlDTO(meta.getId(), url, Instant.ofEpochSecond(token.exp()), TYPE);
    }

    public FilePresignTokenService.PresignVerification verifyPresign(long fileId, String exp, String sig) {
        return presignTokens.verify(fileId, exp, sig);
    }

    static String relativePath(StoredFileMeta meta) {
        Instant createdAt = meta.createdAt() == null ? Instant.now() : meta.createdAt();
        String day = DAY_DIR.format(createdAt.atZone(ZoneOffset.UTC));
        String bucket = String.format(Locale.ROOT, "%02d", Math.floorMod(meta.fileId(), BUCKET_COUNT));
        String extension = meta.extension() == null || meta.extension().isBlank() ? "" : "." + meta.extension();
        return day + "/" + bucket + "/" + meta.fileId() + extension;
    }


    private Path resolveInsideRoot(String relative) {
        Path root = location.root();
        Path candidate = root.resolve(relative).normalize();
        if (!candidate.startsWith(root)) {
            throw new SystemException("存储路径越界（拒绝访问）：" + relative);
        }
        if (Files.isSymbolicLink(candidate)) {
            throw new SystemException("存储路径符号链接被拒绝：" + relative);
        }
        Path parent = candidate.getParent();
        try {
            Path realCandidate = candidate.toRealPath();
            if (!realCandidate.startsWith(root)) {
                throw new SystemException("存储路径经符号链接越界（拒绝访问）：" + relative);
            }
            return realCandidate;
        } catch (NoSuchFileException e) {
        } catch (IOException e) {
            throw new SystemException("存储路径无法解析（拒绝访问）：" + relative, e);
        }
        Path realParent = parent == null ? root : realParent(parent, relative);
        Path real = realParent.resolve(candidate.getFileName() == null ? "" : candidate.getFileName().toString());
        if (!real.startsWith(root)) {
            throw new SystemException("存储路径经符号链接越界（拒绝访问）：" + relative);
        }
        return real;
    }

    private Path realParent(Path parent, String relative) {
        try {
            return parent.toRealPath();
        } catch (IOException e) {
            if (Files.isDirectory(parent)) {
                return parent.toAbsolutePath().normalize();
            }
            return parent.toAbsolutePath().normalize();
        }
    }

    private String requireRelative(String storagePath) {
        if (storagePath.startsWith("/") || storagePath.contains(":\\") || storagePath.startsWith("\\")) {
            throw new SystemException("存储路径必须是相对路径（拒绝访问）：" + storagePath);
        }
        return storagePath;
    }

    private void prepareRoot() {
        Path root = location.root();
        try {
            Files.createDirectories(root);
        } catch (IOException e) {
            throw unusableRoot(root, e);
        }
        if (!Files.isDirectory(root)) {
            throw unusableRoot(root, null);
        }
        if (!Files.isWritable(root)) {
            throw unusableRoot(root, null);
        }
        log.info("文件存储根目录就绪：{}（storageType={}，存储类型记录在文件行上，切换不回改历史行）",
                root, TYPE);
    }

    private static SystemException unusableRoot(Path root, IOException cause) {
        String reason = Files.isDirectory(root) ? "不可写" : "不是目录（或无法创建）";
        String message = "文件存储根目录" + reason + "，拒绝启动：root=" + root
                + "（配置项 platform.file.local-root / platform.file.parameters，见 P1 册 3.3.2）";
        return cause == null ? new SystemException(message) : new SystemException(message, cause);
    }

    private void createDirectories(Path dir) {
        if (dir == null) {
            return;
        }
        try {
            Files.createDirectories(dir);
        } catch (IOException e) {
            throw new SystemException("创建存储目录失败：" + dir, e);
        }
    }

    private Path resolveChunk(String uploadId, int chunkIndex) {
        if (uploadId == null || !uploadId.matches("[A-Za-z0-9-]{1,64}") || chunkIndex < 0) {
            throw new SystemException("非法分片路径");
        }
        return resolveInsideRoot("chunks/" + uploadId + "/"
                + String.format(Locale.ROOT, "%06d.part", chunkIndex));
    }

    private Path resolveChunkDirectory(String uploadId) {
        if (uploadId == null || !uploadId.matches("[A-Za-z0-9-]{1,64}")) {
            throw new SystemException("非法分片路径");
        }
        return resolveInsideRoot("chunks/" + uploadId);
    }

    private void deleteQuietly(Path path) {
        try {
            Files.deleteIfExists(path);
        } catch (IOException e) {
            log.error("删除存储文件失败：{}", path, e);
        }
    }

    private static String resolveContextPath(ApplicationContext applicationContext) {
        try {
            Object value = applicationContext.getEnvironment().getProperty("server.servlet.context-path");
            if (value == null || String.valueOf(value).isBlank()) {
                return DEFAULT_CONTEXT_PATH;
            }
            String path = String.valueOf(value).trim();
            return path.endsWith("/") ? path.substring(0, path.length() - 1) : path;
        } catch (RuntimeException e) {
            return DEFAULT_CONTEXT_PATH;
        }
    }
}
