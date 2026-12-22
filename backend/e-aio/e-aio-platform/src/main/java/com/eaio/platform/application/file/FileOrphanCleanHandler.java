package com.eaio.platform.application.file;

import java.time.Duration;
import java.time.Instant;
import java.util.List;

import com.eaio.platform.api.JobHandler;
import com.eaio.platform.api.dto.JobContext;
import com.eaio.platform.application.FileAppService;
import com.eaio.platform.domain.file.FileMetaFile;
import com.eaio.platform.infrastructure.persistence.FileStore;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.stereotype.Component;

@Component
public class FileOrphanCleanHandler implements JobHandler {

    public static final String CODE = "platform.file.orphan.clean";

    private static final int BATCH_SIZE = 500;

    private static final int MAX_BATCHES = 20;

    private static final Logger log = LoggerFactory.getLogger(FileOrphanCleanHandler.class);

    private final FileStore store;
    private final FileAppService service;
    private final FileParams params;

    public FileOrphanCleanHandler(FileStore store, FileAppService service, FileParams params) {
        this.store = store;
        this.service = service;
        this.params = params;
    }

    @Override
    public String code() {
        return CODE;
    }

    @Override
    public void execute(JobContext ctx) {
        Instant now = Instant.now();
        int softDeleted = softDeleteOrphans(ctx, now);
        int purged = purgeExpired(ctx, now);
        log.info("孤儿文件清理完成：jobCode={} runId={} 软删={} 物理删={}（门槛：未绑定 {} 天软删 / 软删 {} 天物理删）",
                ctx.jobCode(), ctx.runId(), softDeleted, purged, params.orphanRetainDays(), params.purgeDays());
    }

    private int softDeleteOrphans(JobContext ctx, Instant now) {
        Instant before = now.minus(Duration.ofDays(params.orphanRetainDays()));
        int deleted = 0;
        for (int batch = 0; batch < MAX_BATCHES && !ctx.expired(); batch++) {
            List<FileMetaFile> candidates = store.unboundBefore(before, BATCH_SIZE);
            if (candidates.isEmpty()) {
                break;
            }
            for (FileMetaFile row : candidates) {
                if (store.activeBindingCount(row.getId()) > 0) {
                    continue;
                }
                try {
                    if (service.softDeleteOrphan(row, now)) {
                        deleted++;
                        log.info("孤儿文件已软删（未绑定且超过 {} 天）：fileId={}", params.orphanRetainDays(), row.getId());
                    }
                } catch (RuntimeException e) {
                    log.error("孤儿文件软删失败，保留库行待下一轮重试：fileId={}", row.getId(), e);
                }
            }
            if (candidates.size() < BATCH_SIZE) {
                break;
            }
        }
        return deleted;
    }

    private int purgeExpired(JobContext ctx, Instant now) {
        Instant before = now.minus(Duration.ofDays(params.purgeDays()));
        int purged = 0;
        for (int batch = 0; batch < MAX_BATCHES && !ctx.expired(); batch++) {
            List<FileMetaFile> candidates = store.purgeableBefore(before, BATCH_SIZE);
            if (candidates.isEmpty()) {
                break;
            }
            int handled = 0;
            for (FileMetaFile row : candidates) {
                if (!purgeRow(row)) {
                    continue;
                }
                handled++;
                purged++;
            }
            if (handled < BATCH_SIZE) {
                break;
            }
        }
        return purged;
    }

    private boolean purgeRow(FileMetaFile row) {
        try {
            service.purgeContent(row);
        } catch (RuntimeException e) {
            log.error("删除盘上文件失败，保留库行待下一轮重试：fileId={} storagePath={}",
                    row.getId(), row.getStoragePath(), e);
            return false;
        }
        store.purgeBindings(List.of(row.getId()));
        if (store.purgeById(row.getId()) == 0) {
            log.debug("库行已被其他实例删除：fileId={}", row.getId());
        }
        return true;
    }
}
