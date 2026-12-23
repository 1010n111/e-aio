package com.eaio.approval.application;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.when;

import java.util.List;

import com.eaio.iam.api.OrgApi;
import com.eaio.iam.api.dto.TenantContext;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.ObjectProvider;
import org.springframework.security.authentication.UsernamePasswordAuthenticationToken;
import org.springframework.security.core.authority.SimpleGrantedAuthority;
import org.springframework.security.core.context.SecurityContextHolder;

class ApprovalAccessCheckerTest {

    private static final TenantContext CTX = new TenantContext(99L, "u", 1L, "/1", false, "s", 0);

    private final OrgApi orgApi = mock(OrgApi.class);
    private final ObjectProvider<OrgApi> orgApiProvider = mock(ObjectProvider.class);
    private final ApprovalAccessChecker checker = new ApprovalAccessChecker(orgApiProvider);

    @BeforeEach
    void setUp() {
        when(orgApiProvider.getIfAvailable()).thenReturn(orgApi);
        when(orgApi.subtreeIds(1L)).thenReturn(List.of(1L, 3L));
    }

    @AfterEach
    void tearDown() {
        SecurityContextHolder.clearContext();
    }

    private static void auth(String... codes) {
        SecurityContextHolder.getContext().setAuthentication(new UsernamePasswordAuthenticationToken(
                "u", null, List.of(codes).stream().map(SimpleGrantedAuthority::new).toList()));
    }

    @Test
    @DisplayName("审批全部权限仅识别 approval 权限点，不沿用 workflow 权限点")
    void allAuthoritiesAreApprovalScoped() {
        auth("workflow:instance:all", "workflow:task:all");
        assertThat(checker.hasInstanceAllAuthority()).isFalse();
        assertThat(checker.hasTaskAllAuthority()).isFalse();
        auth("approval:instance:all", "approval:task:all");
        assertThat(checker.hasInstanceAllAuthority()).isTrue();
        assertThat(checker.hasTaskAllAuthority()).isTrue();
    }

    @Test
    @DisplayName("组织可见性只覆盖本组织与子树，null 与越界拒绝")
    void orgSubtreeBoundaries() {
        assertThat(checker.orgInSubtree(1L, CTX)).isTrue();
        assertThat(checker.orgInSubtree(3L, CTX)).isTrue();
        assertThat(checker.orgInSubtree(2L, CTX)).isFalse();
        assertThat(checker.orgInSubtree(null, CTX)).isFalse();
        assertThat(checker.orgInSubtree(1L, null)).isFalse();
        TenantContext noOrg = new TenantContext(99L, "u", null, null, false, "s", 0);
        assertThat(checker.orgInSubtree(1L, noOrg)).isFalse();
    }

    @Test
    @DisplayName("超管可跨组织，缺少组织服务时只有本组织放行")
    void superAdminAndMissingOrgApi() {
        TenantContext superAdmin = new TenantContext(99L, "u", 1L, "/1", true, "s", 0);
        assertThat(checker.orgInSubtree(2L, superAdmin)).isTrue();
        when(orgApiProvider.getIfAvailable()).thenReturn(null);
        assertThat(checker.orgInSubtree(3L, CTX)).isFalse();
        assertThat(checker.orgInSubtree(1L, CTX)).isTrue();
    }
}
