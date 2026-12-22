package com.eaio.workflow.application.instance;

import java.time.Duration;
import java.time.Instant;
import java.util.List;

import com.eaio.common.exception.BusinessException;
import com.eaio.iam.api.AccessGrantApi;
import com.eaio.iam.api.DirectoryApi;
import com.eaio.iam.api.dto.AccessGrantCmd;
import com.eaio.workflow.api.WorkflowErrorCode;
import com.eaio.workflow.domain.definition.ProcessDefinition;
import com.eaio.workflow.domain.instance.ProcessInstance;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.beans.factory.ObjectProvider;
import org.springframework.boot.autoconfigure.condition.ConditionalOnProperty;
import org.springframework.stereotype.Component;

@Component
@ConditionalOnProperty(name = "spring.datasource.url")
public class CrossOrgGrantManager {

    private static final Logger log = LoggerFactory.getLogger(CrossOrgGrantManager.class);
    private static final String GRANT_TYPE = "APPROVAL_CROSS_ORG";
    private static final Duration GRANT_TTL = Duration.ofHours(24);
    private static final long FALLBACK_ORG_ID = -1L;

    public record GrantInfo(long grantId, long granteeUserId, String grantType, String resourceCode,
            String businessId, List<Long> orgIds, Instant validFrom, Instant validTo) {
    }

    private final ObjectProvider<AccessGrantApi> accessGrantApiProvider;
    private final ObjectProvider<DirectoryApi> directoryApiProvider;

    public CrossOrgGrantManager(ObjectProvider<AccessGrantApi> accessGrantApiProvider,
            ObjectProvider<DirectoryApi> directoryApiProvider) {
        this.accessGrantApiProvider = accessGrantApiProvider;
        this.directoryApiProvider = directoryApiProvider;
    }

    public GrantInfo grantIfNeeded(ProcessInstance instance, ProcessDefinition definition, Long userId) {
        DirectoryApi directoryApi = directoryApiProvider.getIfAvailable();
        Long primaryOrg = directoryApi == null ? null : directoryApi.getUserPrimaryOrgId(userId);
        if (primaryOrg == null || primaryOrg <= 0 || primaryOrg.equals(instance.getOrgId())) {
            return null;
        }
        String resourceCode = definition == null ? null : definition.getBizResourceCode();
        if (resourceCode == null || resourceCode.isBlank()) {
            throw new BusinessException(WorkflowErrorCode.WF_BIZ_RESOURCE_REQUIRED,
                    "跨组织审批人需要定义配置 bizResourceCode: " + userId);
        }
        AccessGrantApi accessGrantApi = accessGrantApiProvider.getIfAvailable();
        if (accessGrantApi == null) {
            throw new BusinessException(WorkflowErrorCode.WF_CROSS_ORG_GRANT_FAILED, "授权服务不可用");
        }
        Instant now = Instant.now();
        List<Long> orgIds = List.of(instance.getOrgId() == null ? FALLBACK_ORG_ID : instance.getOrgId());
        Instant validTo = now.plus(GRANT_TTL);
        try {
            long grantId = accessGrantApi.grant(new AccessGrantCmd(GRANT_TYPE, userId, resourceCode.trim(),
                    instance.getBizId(), orgIds, now, validTo));
            return new GrantInfo(grantId, userId, GRANT_TYPE, resourceCode.trim(), instance.getBizId(),
                    orgIds, now, validTo);
        } catch (RuntimeException ex) {
            throw new BusinessException(WorkflowErrorCode.WF_CROSS_ORG_GRANT_FAILED, ex);
        }
    }

    public void revokeIfNeeded(ProcessInstance instance, ProcessDefinition definition) {
        if (definition == null || definition.getBizResourceCode() == null
                || definition.getBizResourceCode().isBlank()) {
            return;
        }
        AccessGrantApi accessGrantApi = accessGrantApiProvider.getIfAvailable();
        if (accessGrantApi == null) {
            return;
        }
        try {
            accessGrantApi.revoke(definition.getBizResourceCode().trim(), instance.getBizId());
        } catch (RuntimeException ex) {
            log.warn("回收跨组织授权失败 instanceId={} resourceCode={} bizId={}", instance.getId(),
                    definition.getBizResourceCode(), instance.getBizId(), ex);
        }
    }
}
