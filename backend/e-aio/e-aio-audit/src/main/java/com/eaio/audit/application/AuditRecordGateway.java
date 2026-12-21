package com.eaio.audit.application;

import com.eaio.audit.api.AuditApi;
import com.eaio.audit.api.dto.AuditEventCmd;
import org.springframework.boot.autoconfigure.condition.ConditionalOnProperty;
import org.springframework.stereotype.Component;
import org.springframework.transaction.annotation.Propagation;
import org.springframework.transaction.annotation.Transactional;

/** Strong-mode audit gateway: fails fast if the business call has no transaction. */
@Component
@ConditionalOnProperty(name = "spring.datasource.url")
public class AuditRecordGateway {
    private final AuditApi auditApi;

    public AuditRecordGateway(AuditApi auditApi) {
        this.auditApi = auditApi;
    }

    @Transactional(propagation = Propagation.MANDATORY)
    public void recordStrong(AuditEventCmd cmd) {
        auditApi.record(cmd);
    }
}
