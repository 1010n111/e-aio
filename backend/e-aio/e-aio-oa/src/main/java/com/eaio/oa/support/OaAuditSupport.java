package com.eaio.oa.support;

import java.time.Instant;
import java.util.Map;
import java.util.UUID;

import com.eaio.audit.api.AuditAction;
import com.eaio.audit.api.AuditApi;
import com.eaio.audit.api.AuditResult;
import com.eaio.audit.api.AuditSource;
import com.eaio.audit.api.dto.AuditEventCmd;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.beans.factory.ObjectProvider;
import org.springframework.stereotype.Component;

@Component
public class OaAuditSupport {

    private static final Logger log = LoggerFactory.getLogger(OaAuditSupport.class);

    private final AuditApi auditApi;

    public OaAuditSupport(ObjectProvider<AuditApi> auditApiProvider) {
        this.auditApi = auditApiProvider.getIfAvailable();
    }

    public void record(Long operatorId, Long orgId, String objectType, Object objectId, AuditAction action,
            String summary, Map<String, Object> after) {
        if (auditApi == null) {
            log.debug("AuditApi 不可用，跳过 OA 审计：objectType={} objectId={}", objectType, objectId);
            return;
        }
        try {
            AuditEventCmd cmd = new AuditEventCmd(UUID.randomUUID(), "oa_" + objectType + ":" + objectId,
                    Instant.now(), operatorId, null, orgId, "oa", action, objectType, String.valueOf(objectId),
                    summary, null, after, AuditResult.SUCCESS, null, null, null, null, null, null, null,
                    AuditSource.ASYNC);
            auditApi.record(cmd);
        } catch (RuntimeException ex) {
            log.warn("OA 审计记录失败：objectType={} objectId={} reason={}", objectType, objectId, ex.getMessage());
        }
    }
}
