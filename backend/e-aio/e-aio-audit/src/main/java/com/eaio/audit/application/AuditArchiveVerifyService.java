package com.eaio.audit.application;

import com.baomidou.mybatisplus.core.conditions.query.LambdaQueryWrapper;
import com.eaio.audit.domain.ChainHasher;
import com.eaio.audit.infrastructure.persistence.entity.AlertEntity;
import com.eaio.audit.infrastructure.persistence.entity.ArchiveEntity;
import com.eaio.audit.infrastructure.persistence.mapper.ArchiveMapper;
import com.eaio.audit.infrastructure.persistence.mapper.AuditAlertMapper;
import com.eaio.common.id.IdGenerator;
import com.eaio.platform.api.FileApi;
import com.eaio.platform.api.dto.FileDownloadCmd;
import java.io.IOException;
import java.math.BigDecimal;
import java.nio.charset.StandardCharsets;
import java.time.Instant;
import java.time.temporal.ChronoUnit;
import java.util.List;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.boot.autoconfigure.condition.ConditionalOnProperty;
import org.springframework.core.io.Resource;
import org.springframework.stereotype.Service;

@Service
@ConditionalOnProperty(name = "spring.datasource.url")
public class AuditArchiveVerifyService {

    public static final String ALERT_RULE_CODE = "AUDIT_ARCHIVE_VERIFY_FAILED";

    private static final Logger log = LoggerFactory.getLogger(AuditArchiveVerifyService.class);

    private final ArchiveMapper archiveMapper;
    private final FileApi fileApi;
    private final AuditAlertMapper alertMapper;
    private final IdGenerator idGenerator;
    private final AuditAlertNotificationService notificationService;

    public AuditArchiveVerifyService(ArchiveMapper archiveMapper, FileApi fileApi,
            AuditAlertMapper alertMapper, IdGenerator idGenerator,
            AuditAlertNotificationService notificationService) {
        this.archiveMapper = archiveMapper;
        this.fileApi = fileApi;
        this.alertMapper = alertMapper;
        this.idGenerator = idGenerator;
        this.notificationService = notificationService;
    }

    public Result verifySample(int sampleLimit) {
        int limit = Math.max(1, sampleLimit);
        List<ArchiveEntity> archives = archiveMapper.selectList(new LambdaQueryWrapper<ArchiveEntity>()
                .eq(ArchiveEntity::getStatus, "ARCHIVED")
                .orderByDesc(ArchiveEntity::getCreatedAt)
                .last("LIMIT " + limit));
        int checked = 0;
        int failed = 0;
        for (ArchiveEntity archive : archives) {
            checked++;
            String failure = verifyOne(archive);
            if (failure != null) {
                failed++;
                raiseAlert(archive, failure);
            }
        }
        return new Result(checked, failed);
    }

    private String verifyOne(ArchiveEntity archive) {
        try {
            Resource resource = fileApi.download(FileDownloadCmd.attachment(archive.getFileId(), 0L));
            if (resource == null) {
                return "归档文件不存在 fileId=" + archive.getFileId();
            }
            byte[] bytes = resource.getInputStream().readAllBytes();
            String actualChecksum = ChainHasher.sha256Hex(new String(bytes, StandardCharsets.UTF_8));
            if (archive.getChecksum() == null || !archive.getChecksum().equalsIgnoreCase(actualChecksum)) {
                return "校验和不一致 archiveId=" + archive.getId();
            }
            long actualRows = countLines(bytes);
            if (archive.getRowCount() != null && archive.getRowCount() != actualRows) {
                return "条数不一致 expected=" + archive.getRowCount() + " actual=" + actualRows;
            }
            return null;
        } catch (IOException | RuntimeException ex) {
            log.warn("归档抽检读取失败 archiveId={}", archive.getId(), ex);
            return "归档文件读取失败：" + ex.getMessage();
        }
    }

    private long countLines(byte[] bytes) {
        String text = new String(bytes, StandardCharsets.UTF_8);
        return text.lines().filter(line -> !line.isBlank()).count();
    }

    private void raiseAlert(ArchiveEntity archive, String reason) {
        Instant now = Instant.now();
        String fingerprintMaterial = ALERT_RULE_CODE + ":" + archive.getId() + ":"
                + now.truncatedTo(ChronoUnit.HOURS);
        AlertEntity alert = new AlertEntity();
        alert.setId(idGenerator.nextId());
        alert.setRuleCode(ALERT_RULE_CODE);
        alert.setLevel(3);
        alert.setFingerprint(ChainHasher.sha256Hex(fingerprintMaterial));
        alert.setSubjectKey(archive.getObjectKey());
        alert.setChainKey(archive.getChainKey());
        alert.setHitValue(BigDecimal.valueOf(archive.getId()));
        String detail = "归档抽检失败 archiveId=" + archive.getId() + ", " + reason;
        alert.setDetail(detail.substring(0, Math.min(2048, detail.length())));
        alert.setNotifyChannel("SITE");
        notificationService.prepare(alert);
        alert.setAckStatus("OPEN");
        alert.setCreatedAt(now);
        alert.setCreatedBy(0L);
        alertMapper.insertIfAbsent(alert);
    }

    public record Result(int checked, int failed) {
    }
}
