package com.eaio.mdm.application.instance;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

import java.util.List;
import java.util.Map;

import com.baomidou.mybatisplus.core.conditions.AbstractWrapper;
import com.baomidou.mybatisplus.core.conditions.Wrapper;
import com.baomidou.mybatisplus.extension.plugins.pagination.Page;
import com.baomidou.mybatisplus.core.MybatisConfiguration;
import com.baomidou.mybatisplus.core.metadata.TableInfoHelper;
import com.eaio.common.id.IdGenerator;
import com.eaio.iam.api.OrgApi;
import com.eaio.iam.api.TenantCtxProvider;
import com.eaio.mdm.api.MaintainScope;
import com.eaio.mdm.api.MdAttrDataType;
import com.eaio.mdm.api.dto.MasterDataQuery;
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
import org.apache.ibatis.builder.MapperBuilderAssistant;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.Test;
import org.mockito.ArgumentCaptor;

class MdmInstanceAttrFilterTest {

    @BeforeAll
    static void initTableInfo() {
        MapperBuilderAssistant assistant = new MapperBuilderAssistant(new MybatisConfiguration(), "");
        TableInfoHelper.initTableInfo(assistant, MdInstance.class);
        TableInfoHelper.initTableInfo(assistant, MdType.class);
        TableInfoHelper.initTableInfo(assistant, MdAttribute.class);
    }

    @SuppressWarnings("unchecked")
    @Test
    void filtersNonUniqueAttributeUsingNormalizedStoredValue() {
        MdTypeMapper typeMapper = mock(MdTypeMapper.class);
        MdAttributeMapper attributeMapper = mock(MdAttributeMapper.class);
        MdInstanceMapper instanceMapper = mock(MdInstanceMapper.class);
        MdmInstanceService service = new MdmInstanceService(typeMapper, attributeMapper,
                mock(MdCategoryMapper.class), instanceMapper, mock(MdInstanceKeyMapper.class),
                mock(MdInstanceAliasMapper.class), mock(MdChangeLogMapper.class), mock(MdmCodeGenerator.class),
                mock(IdGenerator.class), mock(TenantCtxProvider.class), mock(OrgApi.class),
                mock(MdmChangeWriter.class), mock(MdmDedupService.class), mock(MdmEventPublisher.class));

        MdType type = new MdType();
        type.setId(5L);
        type.setCode("material");
        type.setStatus("ENABLED");
        type.setMaintainScope(MaintainScope.GLOBAL.name());
        when(typeMapper.selectOne(any())).thenReturn(type);
        MdAttribute color = new MdAttribute();
        color.setId(1L);
        color.setTypeId(5L);
        color.setAttrCode("color");
        color.setDataType(MdAttrDataType.STRING.name());
        color.setStatus("ENABLED");
        color.setUniqueFlag(false);
        when(attributeMapper.selectList(any())).thenReturn(List.of(color));
        when(instanceMapper.selectPage(any(), any())).thenReturn(new Page<>(1, 20));

        MasterDataQuery query = new MasterDataQuery("material", null, null, null, null,
                Map.of("color", "  Red   Blue "), null, null, 1, 20);
        service.getPage(null, query);

        ArgumentCaptor<Wrapper<MdInstance>> captor = ArgumentCaptor.forClass(Wrapper.class);
        verify(instanceMapper).selectPage(any(), captor.capture());
        String sql = captor.getValue().getSqlSegment();
        assertThat(sql).contains("lower(regexp_replace(btrim(normalize(attrs ->>");
        assertThat(((AbstractWrapper<?, ?, ?>) captor.getValue()).getParamNameValuePairs())
                .containsValue("red blue");
    }
}
