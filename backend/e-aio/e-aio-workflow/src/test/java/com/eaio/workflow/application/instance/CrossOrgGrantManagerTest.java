package com.eaio.workflow.application.instance;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

import java.time.Duration;
import java.time.Instant;

import com.eaio.common.exception.BusinessException;
import com.eaio.iam.api.AccessGrantApi;
import com.eaio.iam.api.DirectoryApi;
import com.eaio.iam.api.dto.AccessGrantCmd;
import com.eaio.workflow.domain.definition.ProcessDefinition;
import com.eaio.workflow.domain.instance.ProcessInstance;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.mockito.ArgumentCaptor;
import org.springframework.beans.factory.ObjectProvider;

class CrossOrgGrantManagerTest {

    private final ObjectProvider<AccessGrantApi> accessGrantProvider = mock(ObjectProvider.class);
    private final ObjectProvider<DirectoryApi> directoryProvider = mock(ObjectProvider.class);
    private final AccessGrantApi accessGrantApi = mock(AccessGrantApi.class);
    private final DirectoryApi directoryApi = mock(DirectoryApi.class);
    private final CrossOrgGrantManager manager = new CrossOrgGrantManager(accessGrantProvider, directoryProvider);

    private ProcessInstance instance;
    private ProcessDefinition definition;

    @BeforeEach
    void setUp() {
        when(accessGrantProvider.getIfAvailable()).thenReturn(accessGrantApi);
        when(directoryProvider.getIfAvailable()).thenReturn(directoryApi);
        instance = new ProcessInstance();
        instance.setId(1L);
        instance.setOrgId(10L);
        instance.setBizId("9001");
        definition = new ProcessDefinition();
        definition.setBizResourceCode("finance:payment");
    }

    @Test
    void skipsGrantWhenUserPrimaryOrgMatchesInstanceOrg() {
        when(directoryApi.getUserPrimaryOrgId(19L)).thenReturn(10L);

        assertThat(manager.grantIfNeeded(instance, definition, 19L)).isNull();
        verify(accessGrantApi, never()).grant(any());
    }

    @Test
    void grantsCrossOrgApproverResourceScopedFor24Hours() {
        when(directoryApi.getUserPrimaryOrgId(20L)).thenReturn(20L);
        when(accessGrantApi.grant(any())).thenReturn(77L);
        Instant before = Instant.now();

        CrossOrgGrantManager.GrantInfo info = manager.grantIfNeeded(instance, definition, 20L);

        ArgumentCaptor<AccessGrantCmd> captor = ArgumentCaptor.forClass(AccessGrantCmd.class);
        verify(accessGrantApi).grant(captor.capture());
        AccessGrantCmd cmd = captor.getValue();
        assertThat(cmd.grantType()).isEqualTo("APPROVAL_CROSS_ORG");
        assertThat(cmd.granteeUserId()).isEqualTo(20L);
        assertThat(cmd.resourceCode()).isEqualTo("finance:payment");
        assertThat(cmd.businessId()).isEqualTo("9001");
        assertThat(cmd.orgIds()).containsExactly(10L);
        assertThat(Duration.between(cmd.validFrom(), cmd.validTo())).isEqualTo(Duration.ofHours(24));
        assertThat(cmd.validFrom()).isAfterOrEqualTo(before);
        assertThat(info.grantId()).isEqualTo(77L);
        assertThat(info.granteeUserId()).isEqualTo(20L);
        assertThat(info.validTo()).isEqualTo(cmd.validTo());
    }

    @Test
    void rejectsCrossOrgCandidateWhenDefinitionMissingResourceCode() {
        when(directoryApi.getUserPrimaryOrgId(20L)).thenReturn(20L);
        definition.setBizResourceCode(null);

        assertThatThrownBy(() -> manager.grantIfNeeded(instance, definition, 20L))
                .isInstanceOf(BusinessException.class)
                .satisfies(ex -> assertThat(((BusinessException) ex).getCode()).isEqualTo(23026));
        verify(accessGrantApi, never()).grant(any());
    }

    @Test
    void failsActivationWhenGrantServiceRejects() {
        when(directoryApi.getUserPrimaryOrgId(20L)).thenReturn(20L);
        when(accessGrantApi.grant(any())).thenThrow(new IllegalStateException("iam down"));

        assertThatThrownBy(() -> manager.grantIfNeeded(instance, definition, 20L))
                .isInstanceOf(BusinessException.class)
                .satisfies(ex -> assertThat(((BusinessException) ex).getCode()).isEqualTo(23023));
    }

    @Test
    void revokesGrantForBusinessOnInstanceEndAndSwallowsFailure() {
        manager.revokeIfNeeded(instance, definition);
        verify(accessGrantApi).revoke("finance:payment", "9001");
    }

    @Test
    void skipsRevokeWhenResourceCodeMissing() {
        definition.setBizResourceCode(" ");
        manager.revokeIfNeeded(instance, definition);
        verify(accessGrantApi, never()).revoke(any(), any());
    }
}
