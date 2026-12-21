package com.eaio.iam.application.context;

import com.eaio.iam.api.IamErrorCode;
import com.eaio.iam.api.TenantCtxProvider;
import com.eaio.iam.api.dto.TenantContext;
import com.eaio.iam.infrastructure.persistence.entity.OrgNode;
import com.eaio.iam.infrastructure.persistence.mapper.OrgNodeMapper;
import com.eaio.common.exception.BusinessException;
import org.springframework.boot.autoconfigure.condition.ConditionalOnProperty;
import org.springframework.stereotype.Component;

import java.util.Optional;
import java.util.concurrent.Callable;

@Component
@ConditionalOnProperty(name = "spring.datasource.url")
public class DefaultTenantCtxProvider implements TenantCtxProvider {

    private final OrgNodeMapper orgNodeMapper;

    public DefaultTenantCtxProvider(OrgNodeMapper orgNodeMapper) {
        this.orgNodeMapper = orgNodeMapper;
    }

    @Override
    public Optional<TenantContext> current() {
        return Optional.ofNullable(TenantContextHolder.get());
    }

    @Override
    public TenantContext require() {
        return current().orElseThrow(() -> new BusinessException(IamErrorCode.TENANT_CONTEXT_MISSING));
    }

    @Override
    public Optional<Long> currentOrgId() {
        return current().map(TenantContext::orgId);
    }

    @Override
    public <T> T runAs(long orgId, Callable<T> action) {
        TenantContext previous = TenantContextHolder.get();
        TenantContext base = previous != null ? previous
                : new TenantContext(0L, "system", orgId, null, false, null, 0);
        OrgNode node = orgNodeMapper.selectById(orgId);
        TenantContext next = new TenantContext(base.userId(), base.username(), orgId,
                node == null ? base.orgPath() : node.getPath(), base.superAdmin(), base.sessionId(),
                base.permissionsVersion());
        TenantContextHolder.set(next);
        try {
            return action.call();
        } catch (Exception ex) {
            if (ex instanceof RuntimeException runtime) {
                throw runtime;
            }
            throw new BusinessException(IamErrorCode.TENANT_CONTEXT_INVALID, ex);
        } finally {
            if (previous == null) {
                TenantContextHolder.clear();
            } else {
                TenantContextHolder.set(previous);
            }
        }
    }

    @Override
    public void runAs(long orgId, Runnable action) {
        runAs(orgId, () -> {
            action.run();
            return null;
        });
    }
}
