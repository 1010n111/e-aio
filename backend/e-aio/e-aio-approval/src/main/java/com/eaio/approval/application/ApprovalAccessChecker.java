package com.eaio.approval.application;

import java.util.List;

import com.eaio.iam.api.OrgApi;
import com.eaio.iam.api.dto.TenantContext;
import org.springframework.beans.factory.ObjectProvider;
import org.springframework.boot.autoconfigure.condition.ConditionalOnProperty;
import org.springframework.security.core.Authentication;
import org.springframework.security.core.context.SecurityContextHolder;
import org.springframework.stereotype.Component;

@Component
@ConditionalOnProperty(name = "spring.datasource.url")
public class ApprovalAccessChecker {

    public static final String INSTANCE_ALL = "approval:instance:all";
    public static final String TASK_ALL = "approval:task:all";

    private final ObjectProvider<OrgApi> orgApiProvider;

    public ApprovalAccessChecker(ObjectProvider<OrgApi> orgApiProvider) {
        this.orgApiProvider = orgApiProvider;
    }

    public boolean hasAuthority(String code) {
        Authentication auth = SecurityContextHolder.getContext().getAuthentication();
        if (auth == null) {
            return false;
        }
        return auth.getAuthorities().stream()
                .anyMatch(a -> code.equals(a.getAuthority()));
    }

    public boolean hasInstanceAllAuthority() {
        return hasAuthority(INSTANCE_ALL);
    }

    public boolean hasTaskAllAuthority() {
        return hasAuthority(TASK_ALL);
    }

    public boolean orgInSubtree(Long orgId, TenantContext ctx) {
        if (ctx == null) {
            return false;
        }
        if (ctx.superAdmin()) {
            return true;
        }
        if (ctx.orgId() == null || orgId == null) {
            return false;
        }
        if (ctx.orgId().equals(orgId)) {
            return true;
        }
        OrgApi orgApi = orgApiProvider.getIfAvailable();
        if (orgApi == null) {
            return false;
        }
        List<Long> subtree = orgApi.subtreeIds(ctx.orgId());
        return subtree != null && subtree.contains(orgId);
    }
}
