package com.eaio.mdm.application.instance;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.lenient;
import static org.mockito.Mockito.when;

import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Optional;

import com.eaio.common.id.IdGenerator;
import com.eaio.iam.api.OrgApi;
import com.eaio.iam.api.TenantCtxProvider;
import com.eaio.iam.api.dto.TenantContext;
import com.eaio.mdm.api.MaintainScope;
import com.eaio.mdm.api.MdAttrDataType;
import com.eaio.mdm.api.MdInstanceStatus;
import com.eaio.mdm.api.MdVisibility;
import com.eaio.mdm.api.dto.MasterDataDTO;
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
class MdmInstanceServiceMaskingTest {

    private static final String RAW_ID_CARD = "110101199001011234";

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
    private MdAttribute sensitive;
    private MdAttribute open;

    @BeforeEach
    void setUp() {
        type = new MdType();
        type.setId(5L);
        type.setCode("material");
        type.setStatus("ENABLED");
        type.setMaintainScope(MaintainScope.GLOBAL.name());
        type.setApprovalRequired(false);

        sensitive = new MdAttribute();
        sensitive.setId(1L);
        sensitive.setTypeId(5L);
        sensitive.setAttrCode("idCard");
        sensitive.setDataType(MdAttrDataType.STRING.name());
        sensitive.setSensitive(true);
        sensitive.setRequired(true);
        sensitive.setStatus("ENABLED");

        open = new MdAttribute();
        open.setId(2L);
        open.setTypeId(5L);
        open.setAttrCode("open");
        open.setDataType(MdAttrDataType.STRING.name());
        open.setSensitive(false);
        open.setRequired(false);
        open.setStatus("ENABLED");
    }

    private MdInstance draft() {
        MdInstance instance = new MdInstance();
        instance.setId(1L);
        instance.setTypeId(5L);
        instance.setTypeCode("material");
        instance.setCode("MAT-1");
        instance.setName("旧名称");
        instance.setNameNorm("旧名称");
        instance.setOrgId(null);
        instance.setVisibility(MdVisibility.GLOBAL.name());
        instance.setStatus(MdInstanceStatus.DRAFT.name());
        instance.setVersion(0);
        instance.setAttrs("{\"idCard\":\"" + RAW_ID_CARD + "\",\"open\":\"old\"}");
        return instance;
    }

    private void stubDraftUpdate() {
        when(tenantCtxProvider.currentOrgId()).thenReturn(Optional.empty());
        when(tenantCtxProvider.require()).thenReturn(new TenantContext(1L, "admin", 1L, "/", true, "it", 0));
        when(typeMapper.selectOne(any())).thenReturn(type);
        when(attributeMapper.selectList(any())).thenReturn(List.of(sensitive, open));
        when(instanceMapper.updateById(any(MdInstance.class))).thenReturn(1);
        lenient().when(idGenerator.nextId()).thenReturn(100L);
    }

    @Test
    @DisplayName("maskSensitive 固定长度掩码敏感属性，非敏感属性与 DTO 其他字段保留，原 DTO 不被修改")
    void maskSensitiveReplacesOnlySensitive() {
        when(typeMapper.selectOne(any())).thenReturn(type);
        when(attributeMapper.selectList(any())).thenReturn(List.of(sensitive, open));
        Map<String, Object> attrs = new LinkedHashMap<>();
        attrs.put("idCard", RAW_ID_CARD);
        attrs.put("open", "ok");
        MasterDataDTO source = new MasterDataDTO(1L, "material", "MAT-1", "螺栓", null, 1L, MdVisibility.GLOBAL,
                MdInstanceStatus.ACTIVE, attrs, 2, null, null, null);

        MasterDataDTO masked = service.maskSensitive(source);

        assertThat(masked.attributes()).containsEntry("idCard", "******").containsEntry("open", "ok");
        assertThat(masked.id()).isEqualTo(1L);
        assertThat(masked.code()).isEqualTo("MAT-1");
        assertThat(masked.version()).isEqualTo(2);
        assertThat(source.attributes()).containsEntry("idCard", RAW_ID_CARD);
        assertThat(String.valueOf(masked)).doesNotContain(RAW_ID_CARD);
    }

    @Test
    @DisplayName("更新敏感属性传入 ****** 视为不变更，保留原值且落库不含掩码")
    void updateWithMaskSentinelKeepsOriginal() {
        MdInstance instance = draft();
        when(instanceMapper.selectById(1L)).thenReturn(instance);
        stubDraftUpdate();

        service.update(new MasterDataUpdateCmd(1L, 0, "新名称", null,
                Map.of("idCard", "******", "open", "new"), "r"));

        assertThat(instance.getAttrs()).contains(RAW_ID_CARD).doesNotContain("******").contains("\"new\"");
        assertThat(instance.getName()).isEqualTo("新名称");
    }

    @Test
    @DisplayName("更新敏感属性传空串保留原值")
    void updateWithEmptySensitiveKeepsOriginal() {
        MdInstance instance = draft();
        when(instanceMapper.selectById(1L)).thenReturn(instance);
        stubDraftUpdate();

        service.update(new MasterDataUpdateCmd(1L, 0, "新名称", null,
                Map.of("idCard", "", "open", "new"), "r"));

        assertThat(instance.getAttrs()).contains(RAW_ID_CARD).doesNotContain("******");
    }

    @Test
    @DisplayName("更新敏感属性传 null 保留原值")
    void updateWithNullSensitiveKeepsOriginal() {
        MdInstance instance = draft();
        when(instanceMapper.selectById(1L)).thenReturn(instance);
        stubDraftUpdate();
        Map<String, Object> input = new LinkedHashMap<>();
        input.put("idCard", null);
        input.put("open", "new");

        service.update(new MasterDataUpdateCmd(1L, 0, "新名称", null, input, "r"));

        assertThat(instance.getAttrs()).contains(RAW_ID_CARD).doesNotContain("******");
    }
}
