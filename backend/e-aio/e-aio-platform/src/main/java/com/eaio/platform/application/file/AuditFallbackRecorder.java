package com.eaio.platform.application.file;

import java.util.concurrent.atomic.AtomicLong;

import com.eaio.platform.api.dto.AuditRecord;
import com.eaio.platform.api.port.AuditPort;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.stereotype.Component;

@Component
public class AuditFallbackRecorder {

    public static final String FALLBACK_LOGGER_NAME = "com.eaio.platform.audit.fallback";

    private static final Logger fallbackLog = LoggerFactory.getLogger(FALLBACK_LOGGER_NAME);
    private static final Logger log = LoggerFactory.getLogger(AuditFallbackRecorder.class);

    private final AtomicLong fallbackCount = new AtomicLong();
    private final AtomicLong failureCount = new AtomicLong();

    public void record(AuditPort port, AuditRecord record) {
        if (port == null) {
            fallback(record);
            return;
        }
        try {
            port.record(record);
        } catch (RuntimeException e) {
            failureCount.incrementAndGet();
            log.error("审计端口写入失败（业务不回滚，已计数 platform.audit.fallback.failures）：action={} fileId={}",
                    record.action(), record.fileId(), e);
        }
    }

    public long fallbackCount() {
        return fallbackCount.get();
    }

    public long failureCount() {
        return failureCount.get();
    }

    private void fallback(AuditRecord record) {
        long count = fallbackCount.incrementAndGet();
        fallbackLog.warn("审计降级（未装配 AuditPort）：action={} resource={} fileId={} bizType={} bizId={} "
                        + "operatorId={} orgId={} result={} sizeBytes={} sha256={} traceId={} fallbackCount={}",
                record.action(), record.resource(), record.fileId(), record.bizType(), record.bizId(),
                record.operatorId(), record.orgId(), record.result(), record.sizeBytes(), record.sha256(),
                record.traceId(), count);
    }
}
