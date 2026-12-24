package com.eaio.mdm.application.change;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.verifyNoInteractions;
import static org.mockito.Mockito.when;

import java.time.Instant;
import java.util.List;
import java.util.Optional;

import com.eaio.approval.api.ApprovalApi;
import com.eaio.approval.api.events.ApprovalCompletedEvent;
import com.eaio.audit.api.AuditApi;
import com.eaio.audit.api.AuditResult;
import com.eaio.audit.api.dto.AuditEventCmd;
import com.eaio.common.exception.BusinessException;
import com.eaio.iam.api.OrgApi;
import com.eaio.iam.api.TenantCtxProvider;
import com.eaio.iam.api.dto.TenantContext;
import com.eaio.mdm.api.MdmErrorCode;
import com.eaio.mdm.application.instance.MdmInstanceService;
import com.eaio.mdm.domain.instance.MdChange;
import com.eaio.mdm.infrastructure.persistence.mapper.MdAttributeMapper;
import com.eaio.mdm.infrastructure.persistence.mapper.MdChangeMapper;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.mockito.ArgumentCaptor;

class MdmChangeServiceTest {

    private MdChangeMapper changeMapper;
    private MdAttributeMapper attributeMapper;
    private MdmInstanceService instanceService;
    private ApprovalApi approvalApi;
    private TenantCtxProvider tenantCtxProvider;
    private OrgApi orgApi;
    private AuditApi auditApi;
    private MdmChangeService service;

    @BeforeEach
    void setUp() {
        changeMapper = mock(MdChangeMapper.class);
        attributeMapper = mock(MdAttributeMapper.class);
        instanceService = mock(MdmInstanceService.class);
        approvalApi = mock(ApprovalApi.class);
        tenantCtxProvider = mock(TenantCtxProvider.class);
        orgApi = mock(OrgApi.class);
        auditApi = mock(AuditApi.class);
        service = new MdmChangeService(changeMapper, attributeMapper, instanceService, approvalApi,
                tenantCtxProvider, orgApi, auditApi);
        when(tenantCtxProvider.currentOrgId()).thenReturn(Optional.empty());
        when(attributeMapper.selectList(any())).thenReturn(List.of());
    }

    private MdChange change(String changeType, long applicantId) {
        MdChange change = new MdChange();
        change.setId(3L);
        change.setTypeId(1L);
        change.setTypeCode("material");
        change.setInstanceId(9L);
        change.setChangeType(changeType);
        change.setStatus("PENDING");
        change.setApprovalInstanceId(500L);
        change.setApplicantId(applicantId);
        change.setVersion(2);
        change.setReason("初始化");
        change.setCreatedAt(Instant.parse("2026-12-23T10:00:00Z"));
        return change;
    }

    private ApprovalCompletedEvent event(String bizType, String result) {
        return new ApprovalCompletedEvent("evt-1", Instant.now(), 500L, bizType, "3", result,
                7L, null, 9L, Instant.now());
    }

    @Test
    @DisplayName("审批通过后应用创建并标记生效")
    void appliesApprovedCreate() {
        MdChange change = change("CREATE", 7L);
        when(changeMapper.selectOne(any())).thenReturn(change);

        service.handleApprovalCompleted(event("mdm.change", "APPROVED"));

        verify(instanceService).applyCreateChange(any(), org.mockito.ArgumentMatchers.eq(9L), any());
        assertThat(change.getStatus()).isEqualTo("APPLIED");
        assertThat(change.getAppliedAt()).isNotNull();
        ArgumentCaptor<AuditEventCmd> captor = ArgumentCaptor.forClass(AuditEventCmd.class);
        verify(auditApi).record(captor.capture());
        assertThat(captor.getValue().result()).isEqualTo(AuditResult.SUCCESS);
    }

    @Test
    @DisplayName("审批通过但应用失败时标记录 FAILED 并写失败审计")
    void marksFailedWhenApplyFails() {
        MdChange change = change("UPDATE", 7L);
        when(changeMapper.selectOne(any())).thenReturn(change);
        org.mockito.Mockito.doThrow(new BusinessException(MdmErrorCode.MDM_CHANGE_APPLY_FAILED))
                .when(instanceService).applyUpdateChange(any(), org.mockito.ArgumentMatchers.eq(9L), any());

        service.handleApprovalCompleted(event("mdm.change", "APPROVED"));

        assertThat(change.getStatus()).isEqualTo("FAILED");
        ArgumentCaptor<AuditEventCmd> captor = ArgumentCaptor.forClass(AuditEventCmd.class);
        verify(auditApi).record(captor.capture());
        assertThat(captor.getValue().result()).isEqualTo(AuditResult.FAILURE);
        assertThat(captor.getValue().errorCode()).isEqualTo(MdmErrorCode.MDM_CHANGE_APPLY_FAILED.getCode());
    }

    @Test
    @DisplayName("驳回创建申请回退实例为草稿")
    void rejectsCreateAndReverts() {
        MdChange change = change("CREATE", 7L);
        when(changeMapper.selectOne(any())).thenReturn(change);

        service.handleApprovalCompleted(event("mdm.change", "REJECTED"));

        verify(instanceService).revertCreateChange(change, 9L);
        assertThat(change.getStatus()).isEqualTo("REJECTED");
    }

    @Test
    @DisplayName("撤回创建申请回退实例并标记撤回")
    void withdrawsCreateAndReverts() {
        MdChange change = change("CREATE", 7L);
        when(changeMapper.selectOne(any())).thenReturn(change);

        service.handleApprovalCompleted(event("mdm.change", "WITHDRAWN"));

        verify(instanceService).revertCreateChange(change, 9L);
        assertThat(change.getStatus()).isEqualTo("WITHDRAWN");
    }

    @Test
    @DisplayName("非主数据变更事件与已处理变更被忽略")
    void ignoresUnrelatedAndSettled() {
        service.handleApprovalCompleted(event("workflow.other", "APPROVED"));
        verifyNoInteractions(changeMapper);

        MdChange settled = change("CREATE", 7L);
        settled.setStatus("APPLIED");
        when(changeMapper.selectOne(any())).thenReturn(settled);

        service.handleApprovalCompleted(event("mdm.change", "REJECTED"));

        verify(instanceService, never()).revertCreateChange(any(), org.mockito.ArgumentMatchers.anyLong());
        verifyNoInteractions(auditApi);
    }

    @Test
    @DisplayName("仅申请人可撤回待审批且需审批实例")
    void withdrawGuardsAndDelegates() {
        when(tenantCtxProvider.require())
                .thenReturn(new TenantContext(7L, "u", null, null, false, "s", 1));
        MdChange other = change("UPDATE", 8L);
        when(changeMapper.selectById(3L)).thenReturn(other);
        assertThatThrownBy(() -> service.withdraw(3L, "原因"))
                .isInstanceOfSatisfying(BusinessException.class,
                        e -> assertThat(e.getCode())
                                .isEqualTo(MdmErrorCode.MDM_CHANGE_NOT_WITHDRAWABLE.getCode()));

        MdChange own = change("UPDATE", 7L);
        when(changeMapper.selectById(3L)).thenReturn(own);
        assertThat(service.withdraw(3L, "原因").status().name()).isEqualTo("PENDING");
        verify(approvalApi).withdraw(500L, "原因");
    }

    @Test
    @DisplayName("组织服务失败时查询与可见性过滤返回 25092")
    void mapsOrgServiceFailureToIamUnavailable() {
        when(tenantCtxProvider.currentOrgId()).thenReturn(Optional.of(20L));
        MdChange visibleChange = change("UPDATE", 7L);
        visibleChange.setOrgId(20L);
        when(changeMapper.selectById(3L)).thenReturn(visibleChange);
        when(orgApi.subtreeIds(20L)).thenThrow(new BusinessException(MdmErrorCode.MDM_TYPE_NOT_FOUND));
        assertThatThrownBy(() -> service.get(3L))
                .isInstanceOfSatisfying(BusinessException.class,
                        e -> assertThat(e.getCode()).isEqualTo(MdmErrorCode.MDM_IAM_UNAVAILABLE.getCode()));
        assertThatThrownBy(() -> service.getPage(null))
                .isInstanceOfSatisfying(BusinessException.class,
                        e -> assertThat(e.getCode()).isEqualTo(MdmErrorCode.MDM_IAM_UNAVAILABLE.getCode()));
    }
}
