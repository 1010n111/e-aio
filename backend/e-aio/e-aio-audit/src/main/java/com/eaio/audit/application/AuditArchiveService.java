package com.eaio.audit.application;

import com.baomidou.mybatisplus.core.conditions.query.LambdaQueryWrapper;
import com.eaio.audit.api.AuditAction;
import com.eaio.audit.api.AuditErrorCode;
import com.eaio.audit.api.AuditResult;
import com.eaio.audit.api.AuditSource;
import com.eaio.audit.api.dto.AuditEventCmd;
import com.eaio.audit.api.dto.AuditArchiveDTO;
import com.eaio.audit.api.dto.AuditEventQuery;
import com.eaio.audit.api.dto.ChainVerifyCmd;
import com.eaio.audit.api.dto.ChainVerifyResultDTO;
import com.eaio.audit.domain.AuditHashFields;
import com.eaio.audit.domain.CanonicalJson;
import com.eaio.audit.domain.ChainHasher;
import com.eaio.audit.infrastructure.persistence.entity.ArchiveEntity;
import com.eaio.audit.infrastructure.persistence.entity.AuditEventEntity;
import com.eaio.audit.infrastructure.persistence.entity.ChainRootEntity;
import com.eaio.audit.infrastructure.persistence.mapper.ArchiveMapper;
import com.eaio.audit.infrastructure.persistence.mapper.AuditEventMapper;
import com.eaio.audit.infrastructure.persistence.mapper.ChainRootMapper;
import com.eaio.audit.infrastructure.scheduler.AuditSchedulerLocker;
import com.eaio.common.api.PageResult;
import com.eaio.common.exception.BusinessException;
import com.eaio.common.id.IdGenerator;
import com.eaio.common.json.JsonUtils;
import com.eaio.platform.api.FileApi;
import com.eaio.platform.api.dto.FileDTO;
import com.eaio.platform.api.dto.FileUploadCmd;
import java.io.ByteArrayInputStream;
import java.nio.charset.StandardCharsets;
import java.time.Duration;
import java.time.Instant;
import java.time.YearMonth;
import java.time.ZoneOffset;
import java.time.format.DateTimeFormatter;
import java.time.temporal.ChronoUnit;
import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.UUID;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.boot.autoconfigure.condition.ConditionalOnProperty;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.scheduling.annotation.Scheduled;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

@Service
@ConditionalOnProperty(name = "spring.datasource.url")
public class AuditArchiveService {
    private static final Logger log = LoggerFactory.getLogger(AuditArchiveService.class);
    private static final DateTimeFormatter SUFFIX = DateTimeFormatter.ofPattern("yyyyMM");
    private static final String CHAIN = "GLOBAL";
    private final ArchiveMapper archiveMapper;
    private final AuditEventMapper eventMapper;
    private final ChainRootMapper rootMapper;
    private final AuditChainService chainService;
    private final AuditRecorder recorder;
    private final FileApi fileApi;
    private final JdbcTemplate jdbc;
    private final IdGenerator idGenerator;
    private final AuditJobSettings settings;
    private final AuditSchedulerLocker locker;

    public AuditArchiveService(ArchiveMapper archiveMapper, AuditEventMapper eventMapper,
            ChainRootMapper rootMapper, AuditChainService chainService, AuditRecorder recorder,
            FileApi fileApi, JdbcTemplate jdbc, IdGenerator idGenerator,
            AuditJobSettings settings, AuditSchedulerLocker locker) {
        this.archiveMapper = archiveMapper;
        this.eventMapper = eventMapper;
        this.rootMapper = rootMapper;
        this.chainService = chainService;
        this.recorder = recorder;
        this.fileApi = fileApi;
        this.jdbc = jdbc;
        this.idGenerator = idGenerator;
        this.settings = settings;
        this.locker = locker;
    }

    public PageResult<AuditArchiveDTO> getPage(AuditEventQuery query) {
        AuditEventQuery q = query == null ? new AuditEventQuery(null, null, null, null, null, null, null, null,
                null, null, null, null, null, null, null, 1, 20, null, null) : query;
        Instant end = q.to() == null ? Instant.now() : q.to();
        Instant start = q.from() == null ? end.minus(92, ChronoUnit.DAYS) : q.from();
        if (!start.isBefore(end)) {
            throw new BusinessException(AuditErrorCode.AUDIT_QUERY_RANGE_TOO_LARGE, "开始时间必须早于结束时间");
        }
        int pageNum = Math.max(1, q.pageNum());
        int pageSize = q.pageSize() < 1 ? 20 : Math.min(q.pageSize(), 200);
        LambdaQueryWrapper<ArchiveEntity> wrapper = new LambdaQueryWrapper<ArchiveEntity>()
                .ge(ArchiveEntity::getCreatedAt, start)
                .lt(ArchiveEntity::getCreatedAt, end)
                .orderByDesc(ArchiveEntity::getCreatedAt);
        if (q.keyword() != null && !q.keyword().isBlank()) {
            wrapper.like(ArchiveEntity::getChainKey, q.keyword());
        }
        long total = archiveMapper.selectCount(wrapper);
        long offset = (long) (pageNum - 1) * pageSize;
        List<ArchiveEntity> rows = archiveMapper.selectList(wrapper.last("LIMIT " + pageSize + " OFFSET " + offset));
        return PageResult.from(pageNum, pageSize, total, rows.stream().map(AuditArchiveService::toDTO).toList());
    }

    @Scheduled(cron = "${eaio.audit.archive-cron:0 0 3 1 * *}")
    public void archiveEligible() {
        if (!settings.archiveEnabled()) {
            return;
        }
        Optional<AuditSchedulerLocker.LockHandle> archiveLock =
                locker.tryLock(AuditSchedulerLocker.ARCHIVE_LOCK, Duration.ofMinutes(30));
        if (archiveLock.isEmpty()) {
            return;
        }
        try {
            Optional<AuditSchedulerLocker.LockHandle> maintenanceLock =
                    locker.tryLock(AuditSchedulerLocker.CHAIN_MAINTENANCE_LOCK, Duration.ofMinutes(30));
            if (maintenanceLock.isEmpty()) {
                return;
            }
            try {
                runArchiveEligible();
            } finally {
                maintenanceLock.get().release();
            }
        } finally {
            archiveLock.get().release();
        }
    }

    private void runArchiveEligible() {
        try {
            YearMonth cutoff = YearMonth.now(ZoneOffset.UTC)
                    .minusMonths(Math.max(1, settings.onlineMonths()));
            List<String> partitions = jdbc.queryForList(
                    "SELECT inhrelid::regclass::text FROM pg_inherits WHERE inhparent = "
                            + "'eaio_audit.audit_event'::regclass", String.class);
            List<Map.Entry<YearMonth, String>> months = new ArrayList<>();
            for (String p : partitions) {
                String name = p.contains(".") ? p.substring(p.lastIndexOf('.') + 1) : p;
                if (!name.matches("audit_event_p\\d{6}")) {
                    continue;
                }
                YearMonth m = YearMonth.parse(name.substring("audit_event_p".length()), SUFFIX);
                if (m.isBefore(cutoff)) {
                    months.add(Map.entry(m, "eaio_audit." + name));
                }
            }
            months.sort(Map.Entry.comparingByKey());
            if (months.size() <= 1) {
                return;
            }
            for (int i = 0; i < months.size() - 1; i++) {
                try {
                    archiveMonth(months.get(i).getKey(), months.get(i).getValue());
                } catch (RuntimeException ex) {
                    log.error("审计分区归档失败 month={} partition={}", months.get(i).getKey(),
                            months.get(i).getValue(), ex);
                }
            }
        } catch (RuntimeException ex) {
            log.warn("审计归档任务执行失败", ex);
        }
    }

    @Transactional
    public Long archiveMonth(YearMonth month, String partition) {
        Instant from = month.atDay(1).atStartOfDay().toInstant(ZoneOffset.UTC);
        Instant to = month.plusMonths(1).atDay(1).atStartOfDay().toInstant(ZoneOffset.UTC);
        Long archiveId = idGenerator.nextId();
        Map<String, Object> agg;
        try {
            agg = jdbc.queryForMap("SELECT min(chain_seq) AS min_seq, max(chain_seq) AS max_seq, count(*) AS cnt "
                    + "FROM " + partition + " WHERE chain_key = ?", CHAIN);
        } catch (RuntimeException ex) {
            throw new BusinessException(AuditErrorCode.AUDIT_ARCHIVE_NOT_FOUND, "归档分区不可读", ex);
        }
        Number minSeq = (Number) agg.get("min_seq");
        Number maxSeq = (Number) agg.get("max_seq");
        Number count = (Number) agg.get("cnt");
        if (count == null || count.longValue() == 0) {
            return null;
        }
        long rowCount = count.longValue();
        ChainVerifyResultDTO verify = chainService.verify(
                new ChainVerifyCmd(CHAIN, minSeq.longValue(), maxSeq.longValue(), true));
        if (!verify.verified()) {
            throw new BusinessException(AuditErrorCode.AUDIT_CHAIN_BROKEN,
                    "归档前链校验失败: " + verify.mismatchType());
        }
        ChainRootEntity root = rootMapper.findLatest(CHAIN);
        List<AuditEventEntity> rows = eventMapper.findRange(CHAIN, minSeq.longValue(), maxSeq.longValue());
        if (rows.size() != rowCount) {
            throw new BusinessException(AuditErrorCode.AUDIT_ARCHIVE_RUNNING, "归档区间行数不一致");
        }
        StringBuilder body = new StringBuilder();
        for (AuditEventEntity e : rows) {
            Map<String, Object> item = new LinkedHashMap<>();
            item.put("type", "ROW");
            item.put("event_uid", e.getEventUid());
            item.put("chain_key", e.getChainKey());
            item.put("chain_seq", e.getChainSeq());
            item.put("occurred_at", e.getOccurredAt());
            item.put("chain_fields", eventFields(e));
            item.put("canonicalJson", CanonicalJson.write(eventFields(e)));
            item.put("prev_hash", e.getPrevHash());
            item.put("row_hash", e.getRowHash());
            item.put("hash_algo", e.getHashAlgo());
            body.append(JsonUtils.toJson(item)).append('\n');
        }
        byte[] bytes = body.toString().getBytes(StandardCharsets.UTF_8);
        String checksum = ChainHasher.sha256Hex(body.toString());
        String fileName = "audit-archive-" + CHAIN + "-" + SUFFIX.format(month) + ".jsonl";
        FileDTO file = uploadWithRetry(fileName, bytes, archiveId);
        ArchiveEntity ledger = new ArchiveEntity();
        ledger.setId(archiveId);
        ledger.setChainKey(CHAIN);
        ledger.setFromTime(from);
        ledger.setToTime(to);
        ledger.setFromSeq(minSeq.longValue());
        ledger.setToSeq(maxSeq.longValue());
        ledger.setRowCount(rowCount);
        ledger.setObjectKey(String.valueOf(file.id()));
        ledger.setFileId(file.id());
        ledger.setChecksum(checksum);
        ledger.setCompression("none");
        ledger.setStatus("ARCHIVED");
        ledger.setRootId(root == null ? null : root.getId());
        ledger.setCreatedAt(Instant.now());
        ledger.setCreatedBy(0L);
        ledger.setVersion(0);
        ledger.setDeleted(false);
        archiveMapper.insert(ledger);
        try {
            jdbc.execute("ALTER TABLE eaio_audit.audit_event DETACH PARTITION " + partition);
            Long detached = jdbc.queryForObject("SELECT count(*) FROM " + partition, Long.class);
            if (detached == null || detached != rowCount) {
                throw new BusinessException(AuditErrorCode.AUDIT_ARCHIVE_RUNNING, "detach 后行数不一致，保留分区");
            }
            jdbc.execute("DROP TABLE " + partition);
            ledger.setDetachedAt(Instant.now());
            ledger.setDroppedAt(Instant.now());
            ledger.setUpdatedAt(Instant.now());
            archiveMapper.updateById(ledger);
        } catch (RuntimeException ex) {
            ledger.setStatus("FAILED");
            ledger.setFailReason(truncate(ex.getMessage(), 500));
            ledger.setUpdatedAt(Instant.now());
            archiveMapper.updateById(ledger);
            throw ex;
        }
        try {
            Map<String, Object> after = new LinkedHashMap<>();
            after.put("archiveId", archiveId);
            after.put("month", SUFFIX.format(month));
            after.put("rowCount", rowCount);
            after.put("checksum", checksum);
            recorder.record(new AuditEventCmd(UUID.randomUUID(), CHAIN, Instant.now(), 0L, "system", 0L,
                    "audit", AuditAction.ARCHIVE, "audit_archive", String.valueOf(archiveId),
                    "归档审计分区 " + SUFFIX.format(month), Map.of(), after, AuditResult.SUCCESS, null,
                    null, null, null, null, null, null, AuditSource.SYNC));
        } catch (RuntimeException ex) {
            log.error("归档动作审计写入失败 archiveId={}", archiveId, ex);
        }
        return archiveId;
    }

    private FileDTO uploadWithRetry(String fileName, byte[] bytes, long archiveId) {
        RuntimeException last = null;
        for (int attempt = 1; attempt <= 3; attempt++) {
            try {
                return fileApi.upload(new FileUploadCmd(fileName, "application/x-ndjson", (long) bytes.length,
                        new ByteArrayInputStream(bytes), "audit.archive", archiveId));
            } catch (RuntimeException ex) {
                last = ex;
                if (attempt < 3) {
                    try {
                        Thread.sleep(200L * attempt);
                    } catch (InterruptedException ie) {
                        Thread.currentThread().interrupt();
                        break;
                    }
                }
            }
        }
        throw last == null ? new BusinessException(AuditErrorCode.AUDIT_WRITE_BLOCKED, "归档上传失败") : last;
    }

    private static List<Map.Entry<String, Object>> eventFields(AuditEventEntity e) {
        return AuditHashFields.event(e.getEventUid(), e.getChainKey(), e.getChainSeq(), e.getOccurredAt(),
                e.getOperatorId() == null ? 0L : e.getOperatorId(), e.getOperatorName(),
                e.getOrgId() == null ? 0L : e.getOrgId(), e.getModule(), e.getAction(), e.getObjectType(),
                e.getObjectId(), e.getSummary(), AuditHashFields.parseJson(e.getBeforeValue()),
                AuditHashFields.parseJson(e.getAfterValue()), e.getResult(), e.getErrorCode(), e.getIp(),
                e.getUserAgent(), e.getTraceId(), e.getRequestPath(), e.getDurationMs(), e.getIdempotencyKey(),
                e.getSource());
    }

    private static String truncate(String value, int max) {
        if (value == null) {
            return null;
        }
        return value.length() <= max ? value : value.substring(0, max);
    }

    private static AuditArchiveDTO toDTO(ArchiveEntity e) {
        return new AuditArchiveDTO(e.getId(), e.getChainKey(), e.getFromTime(), e.getToTime(), e.getFromSeq(),
                e.getToSeq(), e.getRowCount() == null ? 0L : e.getRowCount(), e.getObjectKey(), e.getFileId(),
                e.getChecksum(), e.getCompression(), e.getStatus(), e.getFailReason(), e.getRootId(),
                e.getCreatedAt());
    }
}
