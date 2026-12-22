package com.eaio.platform.infrastructure.persistence;

import java.time.Instant;
import java.util.Collection;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Set;

import com.baomidou.mybatisplus.core.conditions.query.LambdaQueryWrapper;
import com.baomidou.mybatisplus.core.metadata.IPage;
import com.baomidou.mybatisplus.core.toolkit.support.SFunction;
import com.baomidou.mybatisplus.extension.plugins.pagination.Page;
import com.eaio.common.exception.SystemException;
import com.eaio.platform.api.dto.FileQuery;
import com.eaio.platform.domain.file.FileBinding;
import com.eaio.platform.domain.file.FileMetaFile;
import com.eaio.platform.domain.file.FileChunk;
import com.eaio.platform.domain.file.FileUploadSession;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.beans.factory.ObjectProvider;
import org.springframework.stereotype.Component;

@Component
public class FileStore {

    private static final Map<String, SFunction<FileMetaFile, ?>> ORDER_COLUMNS = Map.of(
            "originalName", FileMetaFile::getOriginalName,
            "sizeBytes", FileMetaFile::getSizeBytes,
            "createdAt", FileMetaFile::getCreatedAt,
            "uploaderId", FileMetaFile::getUploaderId,
            "source", FileMetaFile::getSource,
            "id", FileMetaFile::getId);

    private static final Logger log = LoggerFactory.getLogger(FileStore.class);

    private static final int DEFAULT_PAGE_SIZE = 20;
    private static final int MAX_PAGE_SIZE = 200;

    private final ObjectProvider<FileMapper> files;
    private final ObjectProvider<FileBindingMapper> bindings;
    private final ObjectProvider<FileUploadSessionMapper> sessions;
    private final ObjectProvider<FileChunkMapper> chunks;

    public FileStore(ObjectProvider<FileMapper> files, ObjectProvider<FileBindingMapper> bindings,
            ObjectProvider<FileUploadSessionMapper> sessions, ObjectProvider<FileChunkMapper> chunks) {
        this.files = files;
        this.bindings = bindings;
        this.sessions = sessions;
        this.chunks = chunks;
    }


    public FileMetaFile rowById(long id) {
        return files().selectById(id);
    }

    public int insert(FileMetaFile row) {
        return files().insert(row);
    }

    public int updateById(FileMetaFile row) {
        return files().updateById(row);
    }

    public int softDelete(FileMetaFile row) {
        return files().deleteById(row);
    }

    public int purgeById(long id) {
        return files().purgeById(id);
    }

    public IPage<FileMetaFile> page(FileQuery query) {
        FileQuery actual = query == null
                ? new FileQuery(null, null, null, null, null, null, null, null, null, null, null, null)
                : query;
        LambdaQueryWrapper<FileMetaFile> wrapper = new LambdaQueryWrapper<>();
        if (actual.originalName() != null && !actual.originalName().isBlank()) {
            wrapper.like(FileMetaFile::getOriginalName, actual.originalName().trim());
        }
        if (actual.uploaderId() != null) {
            wrapper.eq(FileMetaFile::getUploaderId, actual.uploaderId());
        }
        if (actual.uploaderOrgId() != null) {
            wrapper.eq(FileMetaFile::getUploaderOrgId, actual.uploaderOrgId());
        }
        if (actual.source() != null && !actual.source().isBlank()) {
            wrapper.eq(FileMetaFile::getSource, actual.source().trim().toUpperCase(Locale.ROOT));
        }
        if (actual.createdFrom() != null) {
            wrapper.ge(FileMetaFile::getCreatedAt, actual.createdFrom());
        }
        if (actual.createdTo() != null) {
            wrapper.le(FileMetaFile::getCreatedAt, actual.createdTo());
        }
        applyBizFilter(wrapper, actual);
        if (!applyOrder(wrapper, actual.orderBy(), actual.orderDir())) {
            wrapper.orderByDesc(FileMetaFile::getCreatedAt).orderByDesc(FileMetaFile::getId);
        }
        return files().selectPage(new Page<>(pageNum(actual.pageNum()), pageSize(actual.pageSize())), wrapper);
    }

    public List<FileMetaFile> unboundBefore(Instant before, int limit) {
        return files().selectUnboundBefore(before, limit);
    }

    public long activeBindingCount(long fileId) {
        return files().countActiveBindings(fileId);
    }

    public List<FileMetaFile> purgeableBefore(Instant before, int limit) {
        return files().selectPurgeableBefore(before, limit);
    }


    public boolean bindIfAbsent(FileBinding binding) {
        return bindings().bindIfAbsent(binding.getId(), binding.getFileId(), binding.getBizType(),
                binding.getBizId(), binding.getCreatedAt(), binding.getCreatedBy()) > 0;
    }

    public Set<Long> boundFileIds(String bizType, long bizId, Collection<Long> fileIds) {
        return Set.copyOf(bindings().selectBoundFileIds(bizType, bizId, fileIds));
    }

    public List<Long> fileIdsByBiz(String bizType, long bizId) {
        return bindings().selectFileIdsByBiz(bizType, bizId);
    }

    public List<FileMetaFile> rowsByIds(Collection<Long> ids) {
        return files().selectBatchIds(ids);
    }

    public int purgeBindings(Collection<Long> fileIds) {
        return bindings().purgeByFileIds(fileIds);
    }


    public FileUploadSession sessionByUploadId(String uploadId) {
        return sessions().selectByUploadId(uploadId);
    }

    public int insertSession(FileUploadSession session) {
        return sessions().insert(session);
    }

    public int claimMerge(FileUploadSession session, Instant now) {
        return sessions().claimMerge(session.getId(), now);
    }

    public int reopenMerge(FileUploadSession session, Instant now) {
        return sessions().reopenMerge(session.getId(), now);
    }

    public int markSessionDone(FileUploadSession session, long fileId, Instant now) {
        return sessions().markDone(session.getId(), fileId, now);
    }

    public int expireSessions(Instant now) {
        return sessions().expireBefore(now);
    }

    public int expireSession(FileUploadSession session, Instant now) {
        return sessions().expireOne(session.getId(), now);
    }

    public List<FileUploadSession> expiredSessionsBefore(Instant before, int limit) {
        return sessions().selectExpiredBefore(before, limit);
    }

    public int deleteSession(long sessionId) {
        return sessions().deleteById(sessionId);
    }

    public int upsertChunk(FileChunk chunk) {
        return chunks().upsert(chunk);
    }

    public List<FileChunk> chunksFor(long sessionId) {
        return chunks().selectBySessionId(sessionId);
    }

    public int countChunks(long sessionId) {
        return chunks().countBySessionId(sessionId);
    }

    public int deleteChunks(long sessionId) {
        return chunks().deleteBySessionId(sessionId);
    }


    private void applyBizFilter(LambdaQueryWrapper<FileMetaFile> wrapper, FileQuery query) {
        String bizType = query.bizType() == null ? null : query.bizType().trim();
        if (bizType == null || bizType.isEmpty() || query.bizId() == null) {
            return;
        }
        List<Long> ids = fileIdsByBiz(bizType, query.bizId());
        if (ids.isEmpty()) {
            wrapper.eq(FileMetaFile::getId, -1L);
            return;
        }
        wrapper.in(FileMetaFile::getId, ids);
    }

    private static boolean applyOrder(LambdaQueryWrapper<FileMetaFile> wrapper, String orderBy, String orderDir) {
        SFunction<FileMetaFile, ?> column = ORDER_COLUMNS.get(orderBy == null ? "" : orderBy.trim());
        if (column == null) {
            if (orderBy != null && !orderBy.isBlank()) {
                log.warn("忽略非白名单排序列 orderBy={}（登记白名单：{}）", orderBy, ORDER_COLUMNS.keySet());
            }
            return false;
        }
        boolean asc = !"desc".equalsIgnoreCase(orderDir == null ? "" : orderDir.trim());
        wrapper.orderBy(true, asc, column);
        return true;
    }

    private static long pageNum(Integer requested) {
        return requested == null || requested < 1 ? 1L : requested;
    }

    private static long pageSize(Integer requested) {
        if (requested == null) {
            return DEFAULT_PAGE_SIZE;
        }
        return requested < 1 || requested > MAX_PAGE_SIZE ? DEFAULT_PAGE_SIZE : requested;
    }

    private FileMapper files() {
        FileMapper mapper = files.getIfAvailable();
        if (mapper == null) {
            throw new SystemException("文件中心不可用：未配置数据库（无 DataSource/FileMapper）。"
                    + "文件元数据读必须连库，不能静默返回空列表");
        }
        return mapper;
    }

    private FileBindingMapper bindings() {
        FileBindingMapper mapper = bindings.getIfAvailable();
        if (mapper == null) {
            throw new SystemException("文件中心不可用：未配置数据库（无 DataSource/FileBindingMapper）");
        }
        return mapper;
    }

    private FileUploadSessionMapper sessions() {
        FileUploadSessionMapper mapper = sessions.getIfAvailable();
        if (mapper == null) {
            throw new SystemException("文件中心不可用：未配置数据库（无 FileUploadSessionMapper）");
        }
        return mapper;
    }

    private FileChunkMapper chunks() {
        FileChunkMapper mapper = chunks.getIfAvailable();
        if (mapper == null) {
            throw new SystemException("文件中心不可用：未配置数据库（无 FileChunkMapper）");
        }
        return mapper;
    }
}
