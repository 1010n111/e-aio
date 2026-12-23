package com.eaio.mdm.application.instance;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.times;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

import java.time.Instant;
import java.util.List;
import java.util.Map;
import java.util.Optional;

import com.baomidou.mybatisplus.core.MybatisConfiguration;
import com.baomidou.mybatisplus.core.metadata.TableInfoHelper;
import com.eaio.common.exception.BusinessException;
import com.eaio.common.id.IdGenerator;
import com.eaio.common.json.JsonUtils;
import com.eaio.iam.api.OrgApi;
import com.eaio.iam.api.TenantCtxProvider;
import com.eaio.iam.api.dto.TenantContext;
import com.eaio.mdm.api.MdChangeType;
import com.eaio.mdm.api.MdmErrorCode;
import com.eaio.mdm.api.dto.MasterDataMergeCmd;
import com.eaio.mdm.api.dto.MasterDataMergeResultDTO;
import com.eaio.mdm.application.change.MdmChangeWriter;
import com.eaio.mdm.application.config.MdmCodeGenerator;
import com.eaio.mdm.application.event.MdmEventPublisher;
import com.eaio.mdm.domain.config.MdAttribute;
import com.eaio.mdm.domain.config.MdType;
import com.eaio.mdm.domain.instance.MdChange;
import com.eaio.mdm.domain.instance.MdChangeLog;
import com.eaio.mdm.domain.instance.MdInstance;
import com.eaio.mdm.domain.instance.MdInstanceAlias;
import com.eaio.mdm.domain.instance.MdInstanceKey;
import com.eaio.mdm.infrastructure.persistence.mapper.MdAttributeMapper;
import com.eaio.mdm.infrastructure.persistence.mapper.MdCategoryMapper;
import com.eaio.mdm.infrastructure.persistence.mapper.MdChangeLogMapper;
import com.eaio.mdm.infrastructure.persistence.mapper.MdInstanceAliasMapper;
import com.eaio.mdm.infrastructure.persistence.mapper.MdInstanceKeyMapper;
import com.eaio.mdm.infrastructure.persistence.mapper.MdInstanceMapper;
import com.eaio.mdm.infrastructure.persistence.mapper.MdTypeMapper;
import org.apache.ibatis.builder.MapperBuilderAssistant;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.mockito.ArgumentCaptor;

class MergeServiceTest {

    @BeforeAll
    static void initTableInfo() {
        MapperBuilderAssistant assistant = new MapperBuilderAssistant(new MybatisConfiguration(), "");
        TableInfoHelper.initTableInfo(assistant, MdInstance.class);
        TableInfoHelper.initTableInfo(assistant, MdInstanceAlias.class);
        TableInfoHelper.initTableInfo(assistant, MdInstanceKey.class);
        TableInfoHelper.initTableInfo(assistant, MdAttribute.class);
        TableInfoHelper.initTableInfo(assistant, MdType.class);
    }

    private MdTypeMapper typeMapper;
    private MdAttributeMapper attributeMapper;
    private MdInstanceMapper instanceMapper;
    private MdInstanceKeyMapper keyMapper;
    private MdInstanceAliasMapper aliasMapper;
    private MdChangeLogMapper changeLogMapper;
    private IdGenerator idGenerator;
    private TenantCtxProvider tenantCtxProvider;
    private MdmChangeWriter changeWriter;
    private MdmInstanceService service;
    private MdType type;

    @BeforeEach
    void setUp() {
        typeMapper = mock(MdTypeMapper.class);
        attributeMapper = mock(MdAttributeMapper.class);
        instanceMapper = mock(MdInstanceMapper.class);
        keyMapper = mock(MdInstanceKeyMapper.class);
        aliasMapper = mock(MdInstanceAliasMapper.class);
        changeLogMapper = mock(MdChangeLogMapper.class);
        idGenerator = mock(IdGenerator.class);
        tenantCtxProvider = mock(TenantCtxProvider.class);
        changeWriter = mock(MdmChangeWriter.class);
        service = new MdmInstanceService(typeMapper, attributeMapper, mock(MdCategoryMapper.class),
                instanceMapper, keyMapper, aliasMapper, changeLogMapper, mock(MdmCodeGenerator.class),
                idGenerator, tenantCtxProvider, mock(OrgApi.class), changeWriter,
                mock(MdmDedupService.class), mock(MdmEventPublisher.class));
        type = new MdType();
        type.setId(1L);
        type.setCode("account_subject");
        type.setApprovalRequired(false);
        type.setMaintainScope("GLOBAL");
        type.setStatus("ENABLED");
        type.setDedupKeys("[]");
        when(typeMapper.selectOne(any())).thenReturn(type);
        when(tenantCtxProvider.require())
                .thenReturn(new TenantContext(1L, "admin", null, null, true, "s", 1));
        when(tenantCtxProvider.currentOrgId()).thenReturn(Optional.empty());
        when(attributeMapper.selectList(any())).thenReturn(List.of());
        when(idGenerator.nextId()).thenReturn(100L, 101L, 102L, 103L, 104L, 105L, 106L, 107L, 108L, 109L);
        when(instanceMapper.updateById(any(MdInstance.class))).thenReturn(1);
        when(aliasMapper.insert(any(MdInstanceAlias.class))).thenReturn(1);
        when(changeLogMapper.insert(any(MdChangeLog.class))).thenReturn(1);
    }

    private MdInstance instance(long id, long typeId, String code, String status, String attrsJson) {
        MdInstance row = new MdInstance();
        row.setId(id);
        row.setTypeId(typeId);
        row.setTypeCode("account_subject");
        row.setCode(code);
        row.setName("名称" + id);
        row.setStatus(status);
        row.setVisibility("GLOBAL");
        row.setAttrs(attrsJson);
        row.setVersion(0);
        return row;
    }

    private void stubMergeRows(MdInstance... rows) {
        for (MdInstance row : rows) {
            when(instanceMapper.selectById(row.getId())).thenReturn(row);
        }
        when(instanceMapper.selectList(any())).thenReturn(List.of(rows));
    }

    @Test
    @DisplayName("直接合并：保留者优先复制缺失属性，写别名链与合并日志")
    void directMergeCopiesMissingAttributesAndWritesAliasAndHistory() {
        MdInstance survivor = instance(10L, 1L, "S", "ACTIVE", "{\"shared\":\"keep\",\"onlySurvivor\":\"x\"}");
        MdInstance first = instance(20L, 1L, "M1", "ACTIVE", "{\"shared\":\"override\",\"onlyMerged\":\"y\"}");
        MdInstance second = instance(30L, 1L, "M2", "ACTIVE", "{\"onlyMerged\":\"z\"}");
        stubMergeRows(second, survivor, first);
        when(tenantCtxProvider.currentOrgId()).thenReturn(Optional.empty());
        when(typeMapper.selectOne(any())).thenReturn(type);

        MasterDataMergeResultDTO result = service.merge(
                new MasterDataMergeCmd(10L, List.of(20L, 30L), true, "合并重复"));

        assertThat(result.survivorId()).isEqualTo(10L);
        assertThat(result.mergedIds()).containsExactly(20L, 30L);
        assertThat(result.aliasMap()).containsEntry(20L, 10L).containsEntry(30L, 10L);
        assertThat(result.applied()).isTrue();
        assertThat(result.changeId()).isNull();

        ArgumentCaptor<MdChangeLog> logs = ArgumentCaptor.forClass(MdChangeLog.class);
        verify(changeLogMapper, times(3)).insert(logs.capture());
        MdChangeLog survivorLog = logs.getAllValues().get(0);
        assertThat(survivorLog.getInstanceId()).isEqualTo(10L);
        assertThat(survivorLog.getChangeType()).isEqualTo("MERGE");
        Map<String, Object> after = JsonUtils.toMap(survivorLog.getAfterJson());
        assertThat(after).containsEntry("status", "ACTIVE");
        assertThat(((List<?>) after.get("mergedIds")).stream()
                .map(item -> ((Number) item).longValue()).toList()).containsExactly(20L, 30L);
        @SuppressWarnings("unchecked")
        Map<String, Object> attrs = (Map<String, Object>) after.get("attrs");
        assertThat(attrs).containsEntry("shared", "keep").containsEntry("onlySurvivor", "x")
                .containsEntry("onlyMerged", "y");

        ArgumentCaptor<MdInstanceAlias> aliases = ArgumentCaptor.forClass(MdInstanceAlias.class);
        verify(aliasMapper, times(2)).insert(aliases.capture());
        assertThat(aliases.getAllValues()).extracting(MdInstanceAlias::getOldInstanceId)
                .containsExactly(20L, 30L);
        assertThat(aliases.getAllValues()).allSatisfy(alias -> {
            assertThat(alias.getNewInstanceId()).isEqualTo(10L);
            assertThat(alias.getMergedBy()).isEqualTo(1L);
            assertThat(alias.getReason()).isEqualTo("合并重复");
        });
        verify(aliasMapper, times(2)).update(any(), any());
        ArgumentCaptor<MdInstance> updated = ArgumentCaptor.forClass(MdInstance.class);
        verify(instanceMapper, times(3)).updateById(updated.capture());
        assertThat(updated.getAllValues()).anySatisfy(row -> {
            assertThat(row.getId()).isEqualTo(20L);
            assertThat(row.getStatus()).isEqualTo("MERGED");
        });
    }

    @Test
    @DisplayName("开启审批的类型合并只提交申请，不修改实例")
    void approvalTypeSubmitsChangeWithoutMutation() {
        type.setApprovalRequired(true);
        type.setMaintainScope("ORG_AND_SUB");
        when(tenantCtxProvider.require())
                .thenReturn(new TenantContext(1L, "admin", 1L, null, false, "s", 1));
        MdInstance survivor = instance(10L, 1L, "S", "ACTIVE", "{}");
        MdInstance merged = instance(20L, 1L, "M1", "ACTIVE", "{}");
        survivor.setOrgId(1L);
        merged.setOrgId(1L);
        stubMergeRows(survivor, merged);
        MdChange change = new MdChange();
        change.setId(99L);
        when(changeWriter.submit(any(), eq(MdChangeType.MERGE), any(), any(), eq(0), eq("合并"), any()))
                .thenReturn(change);

        MasterDataMergeResultDTO result = service.merge(
                new MasterDataMergeCmd(10L, List.of(20L), false, "合并"));

        assertThat(result.applied()).isFalse();
        assertThat(result.changeId()).isEqualTo(99L);
        verify(instanceMapper, never()).updateById(any(MdInstance.class));
        verify(keyMapper, never()).delete(any());
        verify(aliasMapper, never()).insert(any(MdInstanceAlias.class));
        ArgumentCaptor<Map<String, Object>> afterCaptor = ArgumentCaptor.forClass(Map.class);
        verify(changeWriter).submit(any(), eq(MdChangeType.MERGE), any(), afterCaptor.capture(), eq(0),
                eq("合并"), any());
        assertThat(afterCaptor.getValue()).containsEntry("survivorId", 10L)
                .containsEntry("copyAttributes", false)
                .containsEntry("mergedIds", List.of(20L));
    }

    @Test
    @DisplayName("自合并返回 25061")
    void rejectsSelfMerge() {
        assertInvalid(() -> service.merge(new MasterDataMergeCmd(10L, List.of(10L), false, "合并")),
                MdmErrorCode.MDM_MERGE_SELF);
    }

    @Test
    @DisplayName("保留者已合并返回 25063，非 ACTIVE 返回 25064")
    void rejectsInvalidSurvivorStatus() {
        MdInstance mergedSurvivor = instance(10L, 1L, "S", "MERGED", "{}");
        MdInstance other = instance(20L, 1L, "M1", "ACTIVE", "{}");
        stubMergeRows(mergedSurvivor, other);
        assertInvalid(() -> service.merge(new MasterDataMergeCmd(10L, List.of(20L), false, "合并")),
                MdmErrorCode.MDM_MERGE_ALREADY_MERGED);

        MdInstance draftSurvivor = instance(10L, 1L, "S", "DRAFT", "{}");
        stubMergeRows(draftSurvivor, other);
        assertInvalid(() -> service.merge(new MasterDataMergeCmd(10L, List.of(20L), false, "合并")),
                MdmErrorCode.MDM_MERGE_SURVIVOR_NOT_ACTIVE);
    }

    @Test
    @DisplayName("被合并者已合并返回 25063，状态或类型非法返回 25062")
    void rejectsInvalidMergedStatusOrType() {
        MdInstance survivor = instance(10L, 1L, "S", "ACTIVE", "{}");
        MdInstance mergedMerged = instance(20L, 1L, "M1", "MERGED", "{}");
        stubMergeRows(survivor, mergedMerged);
        assertInvalid(() -> service.merge(new MasterDataMergeCmd(10L, List.of(20L), false, "合并")),
                MdmErrorCode.MDM_MERGE_ALREADY_MERGED);

        MdInstance mergedDraft = instance(20L, 1L, "M1", "DRAFT", "{}");
        stubMergeRows(survivor, mergedDraft);
        assertInvalid(() -> service.merge(new MasterDataMergeCmd(10L, List.of(20L), false, "合并")),
                MdmErrorCode.MDM_MERGE_STATUS_INVALID);

        MdInstance mergedOtherType = instance(20L, 2L, "M1", "ACTIVE", "{}");
        stubMergeRows(survivor, mergedOtherType);
        assertInvalid(() -> service.merge(new MasterDataMergeCmd(10L, List.of(20L), false, "合并")),
                MdmErrorCode.MDM_MERGE_STATUS_INVALID);
    }

    @Test
    @DisplayName("唯一键迁移：保留者缺失属性补入后重建键，唯一冲突跳过不失败")
    void migratesUniqueKeysAndSkipsDuplicateKeyConflict() {
        MdAttribute barcode = new MdAttribute();
        barcode.setId(1L);
        barcode.setTypeId(1L);
        barcode.setAttrCode("barcode");
        barcode.setDataType("STRING");
        barcode.setUniqueFlag(true);
        barcode.setStatus("ENABLED");
        when(attributeMapper.selectList(any())).thenReturn(List.of(barcode));
        when(keyMapper.insert(any(MdInstanceKey.class)))
                .thenThrow(new org.springframework.dao.DuplicateKeyException("dup"));
        MdInstance survivor = instance(10L, 1L, "S", "ACTIVE", "{}");
        MdInstance merged = instance(20L, 1L, "M1", "ACTIVE", "{\"barcode\":\"B1\"}");
        stubMergeRows(survivor, merged);

        MasterDataMergeResultDTO result = service.merge(
                new MasterDataMergeCmd(10L, List.of(20L), true, "合并"));

        assertThat(result.applied()).isTrue();
        assertThat(survivor.getAttrs()).contains("B1");
        verify(keyMapper, times(1)).insert(any(MdInstanceKey.class));
    }

    @Test
    @DisplayName("审批应用合并时版本冲突或保留者非 ACTIVE 返回 25054")
    void applyMergeRejectsVersionConflict() {
        MdInstance survivor = instance(10L, 1L, "S", "ACTIVE", "{}");
        survivor.setVersion(2);
        MdInstance merged = instance(20L, 1L, "M1", "ACTIVE", "{}");
        when(instanceMapper.selectList(any())).thenReturn(List.of(survivor, merged));
        MdChange change = new MdChange();
        change.setChangeType("MERGE");
        change.setVersion(1);
        change.setReason("合并");
        change.setAfterJson(JsonUtils.toJson(Map.of("survivorId", 10L, "mergedIds", List.of(20L),
                "copyAttributes", false)));

        assertInvalid(() -> service.applyMergeChange(change, 1L, Instant.now()),
                MdmErrorCode.MDM_CHANGE_APPLY_FAILED);
        verify(instanceMapper, never()).updateById(any(MdInstance.class));
    }

    private void assertInvalid(org.assertj.core.api.ThrowableAssert.ThrowingCallable action, MdmErrorCode code) {
        assertThatThrownBy(action).isInstanceOfSatisfying(BusinessException.class,
                e -> assertThat(e.getCode()).isEqualTo(code.getCode()));
    }
}
