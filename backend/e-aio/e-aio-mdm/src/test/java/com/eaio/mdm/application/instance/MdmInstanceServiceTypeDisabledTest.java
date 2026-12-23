package com.eaio.mdm.application.instance;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.when;

import java.time.Instant;
import java.util.List;
import java.util.Optional;

import com.eaio.common.exception.BusinessException;
import com.eaio.common.id.IdGenerator;
import com.eaio.iam.api.OrgApi;
import com.eaio.iam.api.TenantCtxProvider;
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
import com.eaio.mdm.domain.instance.MdChange;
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

class MdmInstanceServiceTypeDisabledTest {

    private MdTypeMapper typeMapper;
    private MdAttributeMapper attributeMapper;
    private MdInstanceMapper instanceMapper;
    private MdChangeLogMapper changeLogMapper;
    private TenantCtxProvider tenantCtxProvider;
    private MdmInstanceService service;

    @BeforeEach
    void setUp() {
        typeMapper = mock(MdTypeMapper.class);
        attributeMapper = mock(MdAttributeMapper.class);
        instanceMapper = mock(MdInstanceMapper.class);
        changeLogMapper = mock(MdChangeLogMapper.class);
        tenantCtxProvider = mock(TenantCtxProvider.class);
        service = new MdmInstanceService(typeMapper, attributeMapper, mock(MdCategoryMapper.class),
                instanceMapper, mock(MdInstanceKeyMapper.class), mock(MdInstanceAliasMapper.class), changeLogMapper,
                mock(MdmCodeGenerator.class), mock(IdGenerator.class), tenantCtxProvider, mock(OrgApi.class),
                mock(MdmChangeWriter.class), mock(MdmDedupService.class), mock(MdmEventPublisher.class));
        MdType type = new MdType();
        type.setId(5L);
        type.setCode("material");
        type.setStatus("DISABLED");
        type.setMaintainScope(MaintainScope.GLOBAL.name());
        when(typeMapper.selectOne(any())).thenReturn(type);
        when(tenantCtxProvider.currentOrgId()).thenReturn(Optional.empty());
        when(attributeMapper.selectList(any())).thenReturn(List.of());
    }

    private MdInstance instance(MdInstanceStatus status, int version) {
        MdInstance instance = new MdInstance();
        instance.setId(9L);
        instance.setTypeId(5L);
        instance.setTypeCode("material");
        instance.setCode("MAT-9");
        instance.setName("名称");
        instance.setNameNorm("名称");
        instance.setOrgId(null);
        instance.setVisibility(MdVisibility.GLOBAL.name());
        instance.setStatus(status.name());
        instance.setAttrs("{}");
        instance.setVersion(version);
        return instance;
    }

    private MdChange change(String changeType, int version) {
        MdChange change = new MdChange();
        change.setId(3L);
        change.setTypeId(5L);
        change.setTypeCode("material");
        change.setInstanceId(9L);
        change.setChangeType(changeType);
        change.setVersion(version);
        change.setAfterJson("{\"name\":\"新名称\",\"attrs\":{}}");
        return change;
    }

    private void assertDisabled(Runnable action) {
        assertThatThrownBy(action::run)
                .isInstanceOfSatisfying(BusinessException.class,
                        e -> assertThat(e.getCode()).isEqualTo(MdmErrorCode.MDM_TYPE_DISABLED.getCode()));
    }

    @Test
    void rejectsCreateUnderDisabledType() {
        MasterDataCreateCmd cmd = new MasterDataCreateCmd("material", null, "名称", null, MdVisibility.GLOBAL,
                null, null);
        assertDisabled(() -> service.create(cmd));
    }

    @Test
    void rejectsUpdateUnderDisabledType() {
        when(instanceMapper.selectById(9L)).thenReturn(instance(MdInstanceStatus.DRAFT, 0));
        MasterDataUpdateCmd cmd = new MasterDataUpdateCmd(9L, 0, "名称", null, null, null);
        assertDisabled(() -> service.update(cmd));
    }

    @Test
    void rejectsSubmitUnderDisabledType() {
        when(instanceMapper.selectById(9L)).thenReturn(instance(MdInstanceStatus.DRAFT, 0));
        assertDisabled(() -> service.submit(9L, null));
    }

    @Test
    void rejectsApplyCreateChangeUnderDisabledType() {
        when(instanceMapper.selectById(9L)).thenReturn(instance(MdInstanceStatus.PENDING, 1));
        assertDisabled(() -> service.applyCreateChange(change("CREATE", 1), 7L, Instant.now()));
    }

    @Test
    void rejectsApplyUpdateChangeUnderDisabledType() {
        when(instanceMapper.selectById(9L)).thenReturn(instance(MdInstanceStatus.ACTIVE, 1));
        assertDisabled(() -> service.applyUpdateChange(change("UPDATE", 1), 7L, Instant.now()));
    }
}
