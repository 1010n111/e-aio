package com.eaio.mdm.application.instance;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.lenient;
import static org.mockito.Mockito.when;

import java.util.List;
import java.util.Map;
import java.util.Optional;

import com.eaio.common.exception.BusinessException;
import com.eaio.common.id.IdGenerator;
import com.eaio.iam.api.OrgApi;
import com.eaio.iam.api.TenantCtxProvider;
import com.eaio.iam.api.dto.OrgNodeDTO;
import com.eaio.iam.api.dto.TenantContext;
import com.eaio.mdm.api.MaintainScope;
import com.eaio.mdm.api.MdAttrDataType;
import com.eaio.mdm.api.MdInstanceStatus;
import com.eaio.mdm.api.MdVisibility;
import com.eaio.mdm.api.MdmErrorCode;
import com.eaio.mdm.api.dto.MasterDataCreateCmd;
import com.eaio.mdm.api.dto.MasterDataUpdateCmd;
import com.eaio.mdm.application.change.MdmChangeWriter;
import com.eaio.mdm.application.config.MdmCodeGenerator;
import com.eaio.mdm.application.event.MdmEventPublisher;
import com.eaio.mdm.domain.config.MdAttribute;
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
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.InjectMocks;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;

@ExtendWith(MockitoExtension.class)
class MdmInstanceServiceOrgGuardTest {

    @Mock
    private MdTypeMapper typeMapper;
    @Mock
    private MdAttributeMapper attributeMapper;
    @Mock
    private MdCategoryMapper categoryMapper;
    @Mock
    private MdInstanceMapper instanceMapper;
    @Mock
    private MdInstanceKeyMapper keyMapper;
    @Mock
    private MdInstanceAliasMapper aliasMapper;
    @Mock
    private MdChangeLogMapper changeLogMapper;
    @Mock
    private MdmCodeGenerator codeGenerator;
    @Mock
    private IdGenerator idGenerator;
    @Mock
    private TenantCtxProvider tenantCtxProvider;
    @Mock
    private OrgApi orgApi;
    @Mock
    private MdmChangeWriter changeWriter;
    @Mock
    private MdmDedupService dedupService;
    @Mock
    private MdmEventPublisher eventPublisher;

    @InjectMocks
    private MdmInstanceService service;

    private MdType type;
    private MdAttribute idCard;

    @BeforeEach
    void setUp() {
        type = new MdType();
        type.setId(5L);
        type.setCode("material");
        type.setStatus("ENABLED");
        type.setMaintainScope(MaintainScope.GLOBAL.name());
        type.setApprovalRequired(false);

        idCard = new MdAttribute();
        idCard.setId(1L);
        idCard.setTypeId(5L);
        idCard.setAttrCode("idCard");
        idCard.setDataType(MdAttrDataType.STRING.name());
        idCard.setSensitive(true);
        idCard.setRequired(true);
        idCard.setStatus("ENABLED");
    }

    private MdInstance instance(String visibility, Long orgId) {
        MdInstance instance = new MdInstance();
        instance.setId(1L);
        instance.setTypeId(5L);
        instance.setTypeCode("material");
        instance.setCode("MAT-1");
        instance.setName("旧名称");
        instance.setNameNorm("旧名称");
        instance.setOrgId(orgId);
        instance.setVisibility(visibility);
        instance.setStatus(MdInstanceStatus.DRAFT.name());
        instance.setVersion(0);
        instance.setAttrs("{\"idCard\":\"110101199001011234\"}");
        return instance;
    }

    private void stubRead(MdInstance instance, Long curOrgId) {
        when(instanceMapper.selectById(1L)).thenReturn(instance);
        when(tenantCtxProvider.currentOrgId()).thenReturn(Optional.ofNullable(curOrgId));
        when(typeMapper.selectOne(any())).thenReturn(type);
    }

    private MasterDataUpdateCmd updateCmd() {
        return new MasterDataUpdateCmd(1L, 0, "新名称", null, Map.of("idCard", "******"), "r");
    }

    private static void assertCode(Throwable thrown, MdmErrorCode expected) {
        assertThat(thrown).isInstanceOfSatisfying(BusinessException.class,
                e -> assertThat(e.getCode()).isEqualTo(expected.getCode()));
    }

    @Test
    @DisplayName("GLOBAL 类型非根组织越权维护返回 25071")
    void globalTypeNonRootOrgForbidden() {
        stubRead(instance(MdVisibility.GLOBAL.name(), null), 10L);
        when(orgApi.get(10L)).thenReturn(Optional.of(
                new OrgNodeDTO(10L, "C10", "子组织", null, "ORG", 1L, "/1/10", 2, "ACTIVE", null, 0)));

        assertThatThrownBy(() -> service.update(updateCmd()))
                .isInstanceOfSatisfying(BusinessException.class,
                        e -> assertThat(e.getCode()).isEqualTo(MdmErrorCode.MDM_ORG_FORBIDDEN.getCode()));
    }

    @Test
    @DisplayName("ORG 类型维护他组织实例返回 25071（即便可见）")
    void orgTypeOtherOrgForbidden() {
        type.setMaintainScope(MaintainScope.ORG.name());
        stubRead(instance(MdVisibility.ORG.name(), 20L), 10L);
        when(orgApi.subtreeIds(10L)).thenReturn(List.of(10L, 20L));

        assertThatThrownBy(() -> service.update(updateCmd()))
                .isInstanceOfSatisfying(BusinessException.class,
                        e -> assertThat(e.getCode()).isEqualTo(MdmErrorCode.MDM_ORG_FORBIDDEN.getCode()));
    }

    @Test
    @DisplayName("ORG/ORG_AND_SUB 类型缺少组织上下文返回 25072")
    void orgScopedTypeRequiresOrgContext() {
        for (MaintainScope scope : List.of(MaintainScope.ORG, MaintainScope.ORG_AND_SUB)) {
            type.setMaintainScope(scope.name());
            stubRead(instance(MdVisibility.GLOBAL.name(), null), null);

            assertCode(org.assertj.core.api.Assertions.catchThrowable(() -> service.update(updateCmd())),
                    MdmErrorCode.MDM_ORG_REQUIRED);
        }
    }

    @Test
    @DisplayName("非集团根组织在 ORG/ORG_AND_SUB 类型下创建 GLOBAL 实例返回 25073")
    void nonRootCannotCreateGlobalInstance() {
        for (MaintainScope scope : List.of(MaintainScope.ORG, MaintainScope.ORG_AND_SUB)) {
            type.setMaintainScope(scope.name());
            when(typeMapper.selectOne(any())).thenReturn(type);
            when(tenantCtxProvider.require()).thenReturn(
                    new TenantContext(1L, "admin", 10L, "/1/10", false, "it", 0));
            when(orgApi.get(10L)).thenReturn(Optional.of(
                    new OrgNodeDTO(10L, "C10", "子组织", null, "ORG", 1L, "/1/10", 2, "ACTIVE", null, 0)));
            MasterDataCreateCmd cmd = new MasterDataCreateCmd("material", null, "螺栓", null,
                    MdVisibility.GLOBAL, Map.of(), "r");

            assertCode(org.assertj.core.api.Assertions.catchThrowable(() -> service.create(cmd)),
                    MdmErrorCode.MDM_VISIBILITY_FORBIDDEN);
        }
    }

    @Test
    @DisplayName("ORG_AND_SUB 类型上级组织可维护子树内实例")
    void orgAndSubParentCanMaintainChild() {
        type.setMaintainScope(MaintainScope.ORG_AND_SUB.name());
        MdInstance instance = instance(MdVisibility.ORG.name(), 20L);
        stubRead(instance, 10L);
        when(orgApi.subtreeIds(10L)).thenReturn(List.of(10L, 20L));
        when(attributeMapper.selectList(any())).thenReturn(List.of(idCard));
        when(instanceMapper.updateById(any(MdInstance.class))).thenReturn(1);
        when(tenantCtxProvider.require()).thenReturn(new TenantContext(1L, "admin", 10L, "/1/10", false, "it", 0));
        lenient().when(idGenerator.nextId()).thenReturn(100L);

        service.update(updateCmd());

        assertThat(instance.getName()).isEqualTo("新名称");
        assertThat(instance.getAttrs()).contains("110101199001011234").doesNotContain("******");
    }

    @Test
    @DisplayName("GLOBAL 类型根组织可维护")
    void globalTypeRootOrgAllowed() {
        MdInstance instance = instance(MdVisibility.GLOBAL.name(), null);
        stubRead(instance, 10L);
        when(orgApi.get(10L)).thenReturn(Optional.of(
                new OrgNodeDTO(10L, "C10", "根组织", null, "ORG", null, "/10", 1, "ACTIVE", null, 0)));
        when(attributeMapper.selectList(any())).thenReturn(List.of(idCard));
        when(instanceMapper.updateById(any(MdInstance.class))).thenReturn(1);
        when(tenantCtxProvider.require()).thenReturn(new TenantContext(1L, "admin", 10L, "/10", false, "it", 0));
        lenient().when(idGenerator.nextId()).thenReturn(100L);

        service.update(updateCmd());

        assertThat(instance.getName()).isEqualTo("新名称");
    }
}
