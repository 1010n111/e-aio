package com.eaio.workflow.application.instance;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.when;

import java.util.List;

import com.eaio.common.api.ErrorCode;
import com.eaio.common.exception.BusinessException;
import com.eaio.iam.api.OrgApi;
import com.eaio.iam.api.dto.TenantContext;
import com.eaio.workflow.domain.instance.ProcessInstance;
import com.eaio.workflow.domain.instance.ProcessTask;
import com.eaio.workflow.infrastructure.persistence.mapper.ProcessTaskMapper;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.ObjectProvider;
import org.springframework.security.authentication.UsernamePasswordAuthenticationToken;
import org.springframework.security.core.authority.SimpleGrantedAuthority;
import org.springframework.security.core.context.SecurityContextHolder;

class WorkflowAccessCheckerTest {

    private static final long USER = 99L;
    private static final TenantContext CTX = new TenantContext(USER, "u", 1L, "/1", false, "s", 0);

    private final ProcessTaskMapper taskMapper = mock(ProcessTaskMapper.class);
    private final OrgApi orgApi = mock(OrgApi.class);
    private final ObjectProvider<OrgApi> orgApiProvider = mock(ObjectProvider.class);
    private final WorkflowAccessChecker checker = new WorkflowAccessChecker(taskMapper, orgApiProvider);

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

    private static ProcessInstance instance(long orgId, long initiatorId) {
        ProcessInstance instance = new ProcessInstance();
        instance.setId(10L);
        instance.setOrgId(orgId);
        instance.setInitiatorId(initiatorId);
        return instance;
    }

    private static ProcessTask task(long assigneeId) {
        ProcessTask task = new ProcessTask();
        task.setId(20L);
        task.setInstanceId(10L);
        task.setAssigneeId(assigneeId);
        return task;
    }

    @Test
    @DisplayName("实例全部权限仅在组织子树内生效，跨组织拒绝")
    void instanceAllPermissionLimitedToOrgSubtree() {
        auth("workflow:instance:all");
        assertThatThrownBy(() -> checker.requireInstanceVisible(instance(2L, 999L), CTX, true))
                .isInstanceOf(BusinessException.class)
                .satisfies(e -> assertThat(((BusinessException) e).getCode())
                        .isEqualTo(ErrorCode.FORBIDDEN.getCode()));
        checker.requireInstanceVisible(instance(3L, 999L), CTX, true);
        checker.requireInstanceVisible(instance(1L, 999L), CTX, true);
    }

    @Test
    @DisplayName("任务全部权限同样不跨组织，任务可见性拒绝越权")
    void taskAllPermissionLimitedToOrgSubtree() {
        auth("workflow:task:all");
        ProcessTask task = task(999L);
        assertThatThrownBy(() -> checker.requireTaskVisible(task, instance(2L, 999L), CTX))
                .isInstanceOf(BusinessException.class)
                .extracting(e -> ((BusinessException) e).getCode())
                .isEqualTo(ErrorCode.FORBIDDEN.getCode());
        checker.requireTaskVisible(task, instance(3L, 999L), CTX);
    }

    @Test
    @DisplayName("无权限非参与人同组织也拒绝，参与人与超管放行")
    void participantAndSuperAdminAccess() {
        assertThatThrownBy(() -> checker.requireInstanceVisible(instance(1L, 999L), CTX, false))
                .isInstanceOf(BusinessException.class)
                .extracting(e -> ((BusinessException) e).getCode())
                .isEqualTo(ErrorCode.FORBIDDEN.getCode());
        checker.requireInstanceVisible(instance(1L, USER), CTX, false);
        TenantContext superAdmin = new TenantContext(USER, "u", 1L, "/1", true, "s", 0);
        checker.requireInstanceVisible(instance(2L, 999L), superAdmin, false);
        when(taskMapper.selectCount(org.mockito.ArgumentMatchers.any())).thenReturn(1L);
        checker.requireInstanceVisible(instance(2L, 999L), CTX, false);
    }

    @Test
    @DisplayName("跨模块审批全部权限可查看流程实例与任务")
    void approvalAllPermissionsAccepted() {
        auth("approval:instance:all");
        assertThat(checker.hasInstanceAllAuthority()).isTrue();
        checker.requireInstanceVisible(instance(3L, 999L), CTX, true);
        auth("approval:task:all");
        assertThat(checker.hasTaskAllAuthority()).isTrue();
        checker.requireTaskVisible(task(999L), instance(3L, 999L), CTX);
    }

    @Test
    @DisplayName("缺少组织服务时全部权限仅限本组织")
    void missingOrgApiFallsBackToOwnOrg() {
        when(orgApiProvider.getIfAvailable()).thenReturn(null);
        auth("workflow:instance:all");
        checker.requireInstanceVisible(instance(1L, 999L), CTX, true);
        assertThatThrownBy(() -> checker.requireInstanceVisible(instance(3L, 999L), CTX, true))
                .isInstanceOf(BusinessException.class);
    }
}
