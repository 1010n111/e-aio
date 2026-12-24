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
import com.eaio.mdm.api.MdInstanceStatus;
import com.eaio.mdm.api.MdVisibility;
import com.eaio.mdm.api.MdmErrorCode;
import com.eaio.mdm.api.dto.MasterDataDTO;
import com.eaio.mdm.application.change.MdmChangeWriter;
import com.eaio.mdm.application.config.MdmCodeGenerator;
import com.eaio.mdm.application.event.MdmEventPublisher;
import com.eaio.mdm.domain.config.MdType;
import com.eaio.mdm.domain.instance.MdInstance;
import com.eaio.mdm.domain.instance.MdInstanceAlias;
import com.eaio.mdm.infrastructure.persistence.mapper.MdAttributeMapper;
import com.eaio.mdm.infrastructure.persistence.mapper.MdCategoryMapper;
import com.eaio.mdm.infrastructure.persistence.mapper.MdChangeLogMapper;
import com.eaio.mdm.infrastructure.persistence.mapper.MdInstanceAliasMapper;
import com.eaio.mdm.infrastructure.persistence.mapper.MdInstanceKeyMapper;
import com.eaio.mdm.infrastructure.persistence.mapper.MdInstanceMapper;
import com.eaio.mdm.infrastructure.persistence.mapper.MdTypeMapper;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;

class MdmInstanceServiceReadTest {

    private MdTypeMapper typeMapper;
    private MdInstanceMapper instanceMapper;
    private MdInstanceAliasMapper aliasMapper;
    private OrgApi orgApi;
    private MdmInstanceService service;

    @BeforeEach
    void setUp() {
        typeMapper = mock(MdTypeMapper.class);
        instanceMapper = mock(MdInstanceMapper.class);
        aliasMapper = mock(MdInstanceAliasMapper.class);
        orgApi = mock(OrgApi.class);
        service = new MdmInstanceService(typeMapper, mock(MdAttributeMapper.class), mock(MdCategoryMapper.class),
                instanceMapper, mock(MdInstanceKeyMapper.class), aliasMapper, mock(MdChangeLogMapper.class),
                mock(MdmCodeGenerator.class), mock(IdGenerator.class), mock(TenantCtxProvider.class), orgApi,
                mock(MdmChangeWriter.class), mock(MdmDedupService.class), mock(MdmEventPublisher.class));
        MdType type = new MdType();
        type.setId(5L);
        type.setCode("material");
        when(typeMapper.selectOne(any())).thenReturn(type);
    }

    @Test
    @DisplayName("共享读取沿别名链解析到 ACTIVE，并按组织可见性与系统上下文过滤")
    void activeReadResolvesAliasChainAndVisibility() {
        MdInstance first = instance(1L, 5L, "material", MdInstanceStatus.MERGED, MdVisibility.GLOBAL, null);
        MdInstance second = instance(2L, 5L, "material", MdInstanceStatus.MERGED, MdVisibility.GLOBAL, null);
        MdInstance active = instance(3L, 5L, "material", MdInstanceStatus.ACTIVE, MdVisibility.ORG, 20L);
        when(instanceMapper.selectById(1L)).thenReturn(first);
        when(instanceMapper.selectById(2L)).thenReturn(second);
        when(instanceMapper.selectById(3L)).thenReturn(active);
        when(aliasMapper.selectOne(any())).thenReturn(alias(1L, 2L), alias(2L, 3L));
        when(orgApi.subtreeIds(10L)).thenReturn(List.of(10L));
        when(orgApi.subtreeIds(20L)).thenReturn(List.of(20L));

        Optional<MasterDataDTO> visible = service.getActive(20L, "material", 1L);
        assertThat(visible).isPresent();
        assertThat(visible.get().id()).isEqualTo(3L);
        assertThat(visible.get().status()).isEqualTo(MdInstanceStatus.ACTIVE);
        when(aliasMapper.selectOne(any())).thenReturn(alias(1L, 2L), alias(2L, 3L));
        assertThat(service.getActive(10L, "material", 1L)).isEmpty();
        when(aliasMapper.selectOne(any())).thenReturn(alias(1L, 2L), alias(2L, 3L));
        assertThat(service.getActive(null, "material", 1L)).isPresent();
        assertThat(service.getActive(20L, "material", null)).isEmpty();
    }

    @Test
    @DisplayName("共享读取对停用目标与超过五跳的别名链返回空")
    void activeReadRejectsDisabledTargetAndBrokenAliasChain() {
        MdInstance merged = instance(1L, 5L, "material", MdInstanceStatus.MERGED, MdVisibility.GLOBAL, null);
        MdInstance disabled = instance(2L, 5L, "material", MdInstanceStatus.DISABLED, MdVisibility.GLOBAL, null);
        when(instanceMapper.selectById(1L)).thenReturn(merged);
        when(instanceMapper.selectById(2L)).thenReturn(disabled);
        when(aliasMapper.selectOne(any())).thenReturn(alias(1L, 2L));
        assertThat(service.getActive(20L, "material", 1L)).isEmpty();

        for (long id = 10L; id <= 15L; id++) {
            when(instanceMapper.selectById(id)).thenReturn(
                    instance(id, 5L, "material", MdInstanceStatus.MERGED, MdVisibility.GLOBAL, null));
        }
        when(aliasMapper.selectOne(any())).thenReturn(alias(10L, 11L), alias(11L, 12L), alias(12L, 13L),
                alias(13L, 14L), alias(14L, 15L));
        assertThat(service.getActive(20L, "material", 10L)).isEmpty();
    }

    @Test
    @DisplayName("管理视图返回合并实例的 mergedIntoId，跨组织不可见时抛 25031")
    void adminReadReturnsMergedIntoAndRejectsForeignOrg() {
        MdInstance merged = instance(1L, 5L, "material", MdInstanceStatus.MERGED, MdVisibility.GLOBAL, null);
        when(instanceMapper.selectById(1L)).thenReturn(merged);
        when(aliasMapper.selectOne(any())).thenReturn(alias(1L, 2L));
        assertThat(service.get(20L, 1L).mergedIntoId()).isEqualTo(2L);

        MdInstance foreign = instance(9L, 5L, "material", MdInstanceStatus.ACTIVE, MdVisibility.ORG, 20L);
        when(instanceMapper.selectById(9L)).thenReturn(foreign);
        when(orgApi.subtreeIds(10L)).thenReturn(List.of(10L));
        assertThatThrownBy(() -> service.get(10L, 9L))
                .isInstanceOfSatisfying(BusinessException.class,
                        e -> assertThat(e.getCode()).isEqualTo(MdmErrorCode.MDM_INSTANCE_NOT_FOUND.getCode()));
    }

    private MdInstance instance(Long id, Long typeId, String typeCode, MdInstanceStatus status,
            MdVisibility visibility, Long orgId) {
        MdInstance instance = new MdInstance();
        instance.setId(id);
        instance.setTypeId(typeId);
        instance.setTypeCode(typeCode);
        instance.setCode("C" + id);
        instance.setName("Name" + id);
        instance.setOrgId(orgId);
        instance.setVisibility(visibility.name());
        instance.setStatus(status.name());
        instance.setAttrs("{}");
        instance.setVersion(0);
        return instance;
    }

    private MdInstanceAlias alias(Long oldId, Long newId) {
        MdInstanceAlias alias = new MdInstanceAlias();
        alias.setId(oldId * 100);
        alias.setOldInstanceId(oldId);
        alias.setNewInstanceId(newId);
        return alias;
    }
}
