package com.eaio.mdm.application;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.when;

import java.util.List;
import java.util.Map;

import com.eaio.mdm.api.MdAttrDataType;
import com.eaio.mdm.domain.config.MdAttribute;
import com.eaio.mdm.domain.instance.MdInstance;
import com.eaio.mdm.infrastructure.audit.MdmAuditSnapshotProviders.InstanceSnapshotProvider;
import com.eaio.mdm.infrastructure.persistence.mapper.MdAttributeMapper;
import com.eaio.mdm.infrastructure.persistence.mapper.MdInstanceMapper;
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
}
