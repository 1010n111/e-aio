package com.eaio.iam.api;

import com.eaio.iam.api.dto.TenantContext;

import java.util.Optional;
import java.util.concurrent.Callable;

public interface TenantCtxProvider {
    Optional<TenantContext> current();
    TenantContext require();
    Optional<Long> currentOrgId();
    <T> T runAs(long orgId, Callable<T> action);
    void runAs(long orgId, Runnable action);
}
