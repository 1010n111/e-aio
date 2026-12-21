package com.eaio.iam.application.context;

import com.eaio.iam.api.TenantCtxProvider;
import com.eaio.platform.api.port.OrgContextPort;
import org.springframework.boot.autoconfigure.condition.ConditionalOnProperty;
import org.springframework.stereotype.Component;

import java.util.Optional;

@Component
@ConditionalOnProperty(name = "spring.datasource.url")
public class OrgContextAdapter implements OrgContextPort {

    private final TenantCtxProvider tenantCtxProvider;

    public OrgContextAdapter(TenantCtxProvider tenantCtxProvider) {
        this.tenantCtxProvider = tenantCtxProvider;
    }

    @Override
    public Optional<OrgContext> current() {
        return tenantCtxProvider.current()
                .filter(ctx -> ctx.orgId() != null && ctx.userId() > 0)
                .map(ctx -> new OrgContext(ctx.orgId(), ctx.userId()));
    }
}
