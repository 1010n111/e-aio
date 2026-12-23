package com.eaio.mdm.application;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.when;

import java.util.List;
import java.util.Map;

import com.eaio.mdm.api.MdAttrDataType;
import com.eaio.mdm.domain.config.MdAttribute;
import com.eaio.mdm.domain.config.MdCategory;
import com.eaio.mdm.domain.config.MdType;
import com.eaio.mdm.domain.instance.MdChange;
import com.eaio.mdm.domain.instance.MdInstance;
import com.eaio.mdm.infrastructure.audit.MdmAuditSnapshotProviders.AttributeSnapshotProvider;
import com.eaio.mdm.infrastructure.audit.MdmAuditSnapshotProviders.CategorySnapshotProvider;
import com.eaio.mdm.infrastructure.audit.MdmAuditSnapshotProviders.ChangeSnapshotProvider;
import com.eaio.mdm.infrastructure.audit.MdmAuditSnapshotProviders.InstanceSnapshotProvider;
import com.eaio.mdm.infrastructure.audit.MdmAuditSnapshotProviders.TypeSnapshotProvider;
import com.eaio.mdm.infrastructure.persistence.mapper.MdAttributeMapper;
import com.eaio.mdm.infrastructure.persistence.mapper.MdCategoryMapper;
import com.eaio.mdm.infrastructure.persistence.mapper.MdChangeMapper;
import com.eaio.mdm.infrastructure.persistence.mapper.MdInstanceMapper;
import com.eaio.mdm.infrastructure.persistence.mapper.MdTypeMapper;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;

class MdmAuditSnapshotProviderTest {

    @Test
    @DisplayName("审计快照对敏感属性脱敏，非敏感属性与实例字段保留，非数字 objectId 返回 null")
    @SuppressWarnings("unchecked")
    void instanceSnapshotMasksSensitiveAttributes() {
        MdInstanceMapper instanceMapper = mock(MdInstanceMapper.class);
        MdAttributeMapper attributeMapper = mock(MdAttributeMapper.class);
        MdInstance row = new MdInstance();
        row.setId(7L);
        row.setTypeId(5L);
        row.setTypeCode("material");
        row.setCode("MAT-001");
        row.setName("螺栓");
        row.setOrgId(1L);
        row.setVisibility("GLOBAL");
        row.setStatus("ACTIVE");
        row.setVersion(3);
        row.setAttrs("{\"idCard\":\"110101199001011234\",\"open\":\"ok\"}");
        when(instanceMapper.selectById(7L)).thenReturn(row);
        MdAttribute sensitive = new MdAttribute();
        sensitive.setId(1L);
        sensitive.setTypeId(5L);
        sensitive.setAttrCode("idCard");
        sensitive.setDataType(MdAttrDataType.STRING.name());
        sensitive.setSensitive(true);
        sensitive.setStatus("ENABLED");
        MdAttribute open = new MdAttribute();
        open.setId(2L);
        open.setTypeId(5L);
        open.setAttrCode("open");
        open.setDataType(MdAttrDataType.STRING.name());
        open.setSensitive(false);
        open.setStatus("ENABLED");
        when(attributeMapper.selectList(any())).thenReturn(List.of(sensitive, open));

        InstanceSnapshotProvider provider = new InstanceSnapshotProvider(instanceMapper, attributeMapper);
        assertThat(provider.objectType()).isEqualTo("mdm_instance");
        Map<String, Object> snapshot = (Map<String, Object>) provider.snapshot("7");
        assertThat(snapshot).containsEntry("id", 7L).containsEntry("typeCode", "material")
                .containsEntry("code", "MAT-001").containsEntry("name", "螺栓").containsEntry("status", "ACTIVE");
        Map<String, Object> attributes = (Map<String, Object>) snapshot.get("attributes");
        assertThat(attributes).containsEntry("idCard", "******").containsEntry("open", "ok");
        assertThat(String.valueOf(snapshot)).doesNotContain("110101199001011234");

        assertThat(provider.snapshot("not-a-number")).isNull();
        assertThat(provider.snapshot(" ")).isNull();
        assertThat(provider.snapshot(null)).isNull();
    }

    @Test
    @DisplayName("类型、属性、分类、变更审计快照包含评审要求字段")
    @SuppressWarnings("unchecked")
    void configAndChangeSnapshotsIncludeReviewFields() {
        MdTypeMapper typeMapper = mock(MdTypeMapper.class);
        MdType type = new MdType();
        type.setCode("material");
        type.setName("物料");
        type.setStatus("ENABLED");
        type.setApprovalRequired(true);
        type.setDedupEnabled(true);
        when(typeMapper.selectOne(any())).thenReturn(type);

        MdAttributeMapper attributeMapper = mock(MdAttributeMapper.class);
        MdAttribute attribute = new MdAttribute();
        attribute.setTypeCode("material");
        attribute.setAttrCode("color");
        attribute.setName("颜色");
        attribute.setEditable(true);
        attribute.setSensitive(true);
        attribute.setIndexed(true);
        attribute.setStatus("ENABLED");
        when(attributeMapper.selectOne(any())).thenReturn(attribute);

        MdCategoryMapper categoryMapper = mock(MdCategoryMapper.class);
        MdCategory category = new MdCategory();
        category.setId(3L);
        category.setCode("root");
        category.setName("根");
        category.setStatus("ENABLED");
        when(categoryMapper.selectById(3L)).thenReturn(category);

        MdChangeMapper changeMapper = mock(MdChangeMapper.class);
        MdChange change = new MdChange();
        change.setId(8L);
        change.setBeforeJson("{\"color\":\"red\"}");
        change.setAfterJson("{\"color\":\"blue\"}");
        change.setStatus("PENDING");
        when(changeMapper.selectById(8L)).thenReturn(change);

        Map<String, Object> typeMap = (Map<String, Object>) new TypeSnapshotProvider(typeMapper)
                .snapshot("material");
        assertThat(typeMap).containsEntry("approvalRequired", true).containsEntry("dedupEnabled", true);
        Map<String, Object> attrMap = (Map<String, Object>) new AttributeSnapshotProvider(attributeMapper)
                .snapshot("material:color");
        assertThat(attrMap).containsEntry("sensitive", true).containsEntry("editable", true)
                .containsEntry("indexed", true).containsEntry("status", "ENABLED");
        Map<String, Object> categoryMap = (Map<String, Object>) new CategorySnapshotProvider(categoryMapper)
                .snapshot("3");
        assertThat(categoryMap).containsEntry("status", "ENABLED");
        Map<String, Object> changeMap = (Map<String, Object>) new ChangeSnapshotProvider(changeMapper)
                .snapshot("8");
        assertThat(changeMap).containsEntry("beforeJson", "{\"color\":\"red\"}")
                .containsEntry("afterJson", "{\"color\":\"blue\"}");
    }
}
