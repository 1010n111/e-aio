package com.eaio.mdm.application.instance;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.when;

import java.util.List;
import java.util.Optional;

import com.eaio.common.exception.BusinessException;
import com.eaio.common.id.IdGenerator;
import com.eaio.iam.api.OrgApi;
import com.eaio.iam.api.TenantCtxProvider;
import com.eaio.iam.api.dto.TenantContext;
import com.eaio.mdm.api.MaintainScope;
import com.eaio.mdm.api.MdInstanceStatus;
import com.eaio.mdm.api.MdVisibility;
import com.eaio.mdm.api.MdmErrorCode;
import com.eaio.mdm.api.dto.MasterDataCreateCmd;
import com.eaio.mdm.api.dto.MasterDataUpdateCmd;
import com.eaio.mdm.application.change.MdmChangeWriter;
import com.eaio.mdm.application.config.MdmCodeGenerator;
import com.eaio.mdm.application.event.MdmEventPublisher;
import com.eaio.mdm.domain.config.MdType;
import com.eaio.mdm.domain.instance.MdInstance;
import com.eaio.mdm.infrastructure.persistence.mapper.MdAttributeMapper;
import com.eaio.mdm.infrastructure.persistence.mapper.MdCategoryMapper;
import com.eaio.mdm.infrastructure.persistence.mapper.MdChangeLogMapper;
import com.eaio.mdm.infrastructure.persistence.mapper.MdInstanceAliasMapper;
import com.eaio.mdm.infrastructure.persistence.mapper.MdInstanceKeyMapper;
import com.eaio.mdm.infrastructure.persistence.mapper.MdInstanceMapper;
import com.eaio.mdm.infrastructure.persistence.mapper.MdTypeMapper;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;

class MdmInstanceServiceIamTest {

    private MdTypeMapper typeMapper;
    private MdInstanceMapper instanceMapper;
    private TenantCtxProvider tenantCtxProvider;
    private OrgApi orgApi;
    private MdmInstanceService service;
    private MdType type;

    @BeforeEach
    void setUp() {
        typeMapper = mock(MdTypeMapper.class);
        instanceMapper = mock(MdInstanceMapper.class);
        tenantCtxProvider = mock(TenantCtxProvider.class);
        orgApi = mock(OrgApi.class);
        service = new MdmInstanceService(typeMapper, mock(MdAttributeMapper.class), mock(MdCategoryMapper.class),
                instanceMapper, mock(MdInstanceKeyMapper.class), mock(MdInstanceAliasMapper.class),
                mock(MdChangeLogMapper.class), mock(MdmCodeGenerator.class), mock(IdGenerator.class),
                tenantCtxProvider, orgApi, mock(MdmChangeWriter.class), mock(MdmDedupService.class),
                mock(MdmEventPublisher.class));
        type = new MdType();
        type.setId(5L);
        type.setCode("material");
        type.setStatus("ENABLED");
        type.setMaintainScope(MaintainScope.GLOBAL.name());
        type.setApprovalRequired(false);
        when(typeMapper.selectOne(any())).thenReturn(type);
        when(tenantCtxProvider.currentOrgId()).thenReturn(Optional.of(10L));
        when(tenantCtxProvider.require()).thenReturn(new TenantContext(1L, "admin", 10L, "/10", false, "it", 0));
    }

    private MdInstance instance(MdVisibility visibility, Long orgId) {
        MdInstance instance = new MdInstance();
        instance.setId(9L);
        instance.setTypeId(5L);
        instance.setTypeCode("material");
        instance.setCode("MAT-9");
        instance.setName("名称");
        instance.setNameNorm("名称");
        instance.setOrgId(orgId);
        instance.setVisibility(visibility.name());
        instance.setStatus(MdInstanceStatus.DRAFT.name());
        instance.setAttrs("{}");
        instance.setVersion(0);
        return instance;
    }

    private void assertIamUnavailable(Runnable action) {
        assertThatThrownBy(action::run)
                .isInstanceOfSatisfying(BusinessException.class,
                        e -> assertThat(e.getCode()).isEqualTo(MdmErrorCode.MDM_IAM_UNAVAILABLE.getCode()));
    }

    @Test
    void createMapsOrgLookupFailure() {
        when(orgApi.get(10L)).thenThrow(new BusinessException(MdmErrorCode.MDM_ORG_FORBIDDEN));
        MasterDataCreateCmd cmd = new MasterDataCreateCmd("material", null, "名称", null, MdVisibility.GLOBAL,
                null, null);
        assertIamUnavailable(() -> service.create(cmd));
    }

    @Test
    void updateMapsRootLookupFailure() {
        when(instanceMapper.selectById(9L)).thenReturn(instance(MdVisibility.GLOBAL, null));
        when(orgApi.get(10L)).thenThrow(new BusinessException(MdmErrorCode.MDM_ORG_FORBIDDEN));
        MasterDataUpdateCmd cmd = new MasterDataUpdateCmd(9L, 0, "名称", null, null, null);
        assertIamUnavailable(() -> service.update(cmd));
    }

    @Test
    void updateMapsSubtreeLookupFailure() {
        type.setMaintainScope(MaintainScope.ORG_AND_SUB.name());
        when(instanceMapper.selectById(9L)).thenReturn(instance(MdVisibility.ORG, 20L));
        when(orgApi.subtreeIds(10L))
                .thenReturn(List.of(10L, 20L))
                .thenThrow(new BusinessException(MdmErrorCode.MDM_ORG_FORBIDDEN));
        MasterDataUpdateCmd cmd = new MasterDataUpdateCmd(9L, 0, "名称", null, null, null);
        assertIamUnavailable(() -> service.update(cmd));
    }

    @Test
    void visibilityMapsSubtreeLookupFailure() {
        when(instanceMapper.selectById(9L)).thenReturn(instance(MdVisibility.ORG, 20L));
        when(orgApi.subtreeIds(10L)).thenThrow(new BusinessException(MdmErrorCode.MDM_ORG_FORBIDDEN));
        assertIamUnavailable(() -> service.get(10L, 9L));
    }
}
