package com.eaio.audit.infrastructure.integration;

import com.eaio.audit.api.AuditAction;
import com.eaio.audit.api.AuditResult;
import com.eaio.audit.api.AuditSource;
import com.eaio.audit.api.AuditApi;
import com.eaio.audit.api.dto.AuditEventCmd;
import com.eaio.platform.api.dto.AuditRecord;
import com.eaio.platform.api.port.AuditPort;
import java.time.Instant;
import java.util.LinkedHashMap;
import java.util.Map;
import java.util.UUID;
import org.springframework.boot.autoconfigure.condition.ConditionalOnProperty;
import org.springframework.stereotype.Component;

/** Audit-side adapter for the platform-owned file audit port. */
@Component
@ConditionalOnProperty(name = "spring.datasource.url")
public class PlatformAuditPortAdapter implements AuditPort {
    private final AuditApi auditApi;

    public PlatformAuditPortAdapter(AuditApi auditApi) {
        this.auditApi = auditApi;
    }

    @Override
    public void record(AuditRecord record) {
        AuditAction action = switch (record.action()) {
            case "UPLOAD" -> AuditAction.CREATE;
            case "DELETE", "PURGE" -> AuditAction.DELETE;
            case "BIND", "UNBIND" -> AuditAction.UPDATE;
            case "DOWNLOAD", "DOWNLOAD_DENIED" -> AuditAction.READ;
            default -> AuditAction.UPDATE;
        };
        AuditResult result = switch (record.result()) {
            case "DENIED", "FAILED" -> AuditResult.FAILURE;
            default -> AuditResult.SUCCESS;
        };
        Map<String, Object> after = new LinkedHashMap<>();
        after.put("action", record.action());
        after.put("resource", record.resource());
        after.put("fileId", record.fileId());
        after.put("bizType", record.bizType());
        after.put("bizId", record.bizId());
        after.put("sizeBytes", record.sizeBytes());
        after.put("sha256", record.sha256());
        AuditEventCmd cmd = new AuditEventCmd(UUID.randomUUID(), null, Instant.now(), record.operatorId(),
                null, record.orgId(), "platform", action, record.resource(),
                record.fileId() == null ? null : String.valueOf(record.fileId()),
                record.action() + " " + record.resource(), null, after, result, null, null, null,
                record.traceId(), null, null, null, AuditSource.SYNC);
        auditApi.record(cmd);
    }
}
