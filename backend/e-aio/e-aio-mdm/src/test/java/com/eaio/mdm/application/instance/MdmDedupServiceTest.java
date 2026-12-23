package com.eaio.mdm.application.instance;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.assertj.core.api.Assertions.within;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.when;

import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

import com.baomidou.mybatisplus.core.MybatisConfiguration;
import com.baomidou.mybatisplus.core.metadata.TableInfoHelper;
import com.eaio.common.exception.BusinessException;
import com.eaio.common.json.JsonUtils;
import com.eaio.iam.api.OrgApi;
import com.eaio.mdm.api.MdmErrorCode;
import com.eaio.mdm.api.dto.DuplicateCandidateDTO;
import com.eaio.mdm.api.dto.DuplicateDetectCmd;
import com.eaio.mdm.domain.config.MdAttribute;
import com.eaio.mdm.domain.config.MdType;
import com.eaio.mdm.domain.instance.MdInstance;
import com.eaio.mdm.domain.instance.MdInstanceKey;
import com.eaio.mdm.infrastructure.persistence.mapper.MdAttributeMapper;
import com.eaio.mdm.infrastructure.persistence.mapper.MdInstanceMapper;
import com.eaio.mdm.infrastructure.persistence.mapper.MdTypeMapper;
import org.apache.ibatis.builder.MapperBuilderAssistant;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;

class MdmDedupServiceTest {

    @BeforeAll
    static void initTableInfo() {
        MapperBuilderAssistant assistant = new MapperBuilderAssistant(new MybatisConfiguration(), "");
        TableInfoHelper.initTableInfo(assistant, MdInstance.class);
        TableInfoHelper.initTableInfo(assistant, MdInstanceKey.class);
        TableInfoHelper.initTableInfo(assistant, MdAttribute.class);
        TableInfoHelper.initTableInfo(assistant, MdType.class);
    }

    private MdTypeMapper typeMapper;
    private MdAttributeMapper attributeMapper;
    private MdInstanceMapper instanceMapper;
    private OrgApi orgApi;
    private MdmDedupService service;

    @BeforeEach
    void setUp() {
        typeMapper = mock(MdTypeMapper.class);
        attributeMapper = mock(MdAttributeMapper.class);
        instanceMapper = mock(MdInstanceMapper.class);
        orgApi = mock(OrgApi.class);
        service = new MdmDedupService(typeMapper, attributeMapper, instanceMapper, orgApi, 0.85, 2000);
        MdType type = new MdType();
        type.setId(1L);
        type.setCode("material");
        type.setDedupKeys("[\"spec\",\"unit\"]");
        when(typeMapper.selectOne(any())).thenReturn(type);
        List<MdAttribute> definitions = new ArrayList<>();
        definitions.add(attribute("spec", false));
        definitions.add(attribute("unit", false));
        definitions.add(attribute("barcode", true));
        when(attributeMapper.selectList(any())).thenReturn(definitions);
    }

    private MdAttribute attribute(String code, boolean unique) {
        MdAttribute def = new MdAttribute();
        def.setId((long) code.hashCode());
        def.setTypeId(1L);
        def.setAttrCode(code);
        def.setDataType("STRING");
        def.setUniqueFlag(unique);
        def.setStatus("ENABLED");
        return def;
    }

    private MdInstance instance(long id, String code, String name, String status, String attrsJson) {
        MdInstance row = new MdInstance();
        row.setId(id);
        row.setTypeId(1L);
        row.setTypeCode("material");
        row.setCode(code);
        row.setName(name);
        row.setNameNorm(MdmInstanceValidator.normalizeName(name));
        row.setStatus(status);
        row.setVisibility("GLOBAL");
        row.setAttrs(attrsJson);
        row.setVersion(0);
        return row;
    }

    private Map<String, Object> attrs(String spec, String unit) {
        Map<String, Object> attrs = new LinkedHashMap<>();
        attrs.put("spec", spec);
        attrs.put("unit", unit);
        return attrs;
    }

    @Test
    @DisplayName("bigram Jaccard 先做名称归一化并覆盖阈值边界")
    void bigramJaccardNormalizesAndHandlesBoundary() {
        assertThat(MdmDedupService.bigramJaccard("螺丝 M6", "螺丝m6")).isEqualTo(1.0);
        assertThat(MdmDedupService.bigramJaccard("abcd", "abce")).isCloseTo(0.5, within(1e-9));
        assertThat(MdmDedupService.bigramJaccard("", "abc")).isZero();
        MdmDedupService low = new MdmDedupService(typeMapper, attributeMapper, instanceMapper, mock(OrgApi.class),
                0.5, 2000);
        MdInstance candidate = instance(1L, "M1", "abce", "ACTIVE", "{}");
        when(instanceMapper.selectList(any())).thenReturn(List.of(candidate));
        List<DuplicateCandidateDTO> lowHits = low.detect(null,
                new DuplicateDetectCmd("material", null, null, "abcd", null, true));
        assertThat(lowHits).hasSize(1);
        assertThat(lowHits.get(0).matchedBy()).isEqualTo("FUZZY");
        when(instanceMapper.selectList(any())).thenReturn(List.of(candidate));
        assertThat(service.detect(null, new DuplicateDetectCmd("material", null, null, "abcd", null, true)))
                .isEmpty();
    }

    @Test
    @DisplayName("四类匹配同时返回，按分数排序并保留最优来源")
    void detectsFourTypesAndKeepsBestSource() {
        MdInstance codeHit = instance(1L, "MAT1", "其他名称", "ACTIVE", "{}");
        MdInstance nameAndKeyHit = instance(2L, "MAT2", "螺丝 M6", "ACTIVE",
                JsonUtils.toJson(attrs("A", "个")));
        MdInstance keyHit = instance(3L, "MAT3", "另一个", "DRAFT", JsonUtils.toJson(attrs("A", "个")));
        MdInstance fuzzyHit = instance(4L, "MAT4", "螺丝m6", "DISABLED", "{}");
        MdInstance nonKeyHit = instance(5L, "MAT5", "不匹配", "ACTIVE", JsonUtils.toJson(attrs("B", "个")));
        when(instanceMapper.selectList(any())).thenReturn(
                List.of(codeHit),
                List.of(nameAndKeyHit),
                List.of(nameAndKeyHit, keyHit, nonKeyHit),
                List.of(fuzzyHit));
        List<DuplicateCandidateDTO> result = service.detect(null, new DuplicateDetectCmd("material", null,
                "MAT1", "螺丝 M6", attrs("A", "个"), true));
        assertThat(result).extracting(DuplicateCandidateDTO::instanceId).containsExactly(1L, 4L, 2L, 3L);
        assertThat(result).extracting(DuplicateCandidateDTO::matchedBy)
                .containsExactly("CODE", "FUZZY", "NAME", "KEYS");
        assertThat(result).extracting(DuplicateCandidateDTO::score).containsExactly(1.0, 1.0, 0.95, 0.90);
        assertThat(result.get(2).status().name()).isEqualTo("ACTIVE");
    }

    @Test
    @DisplayName("模糊候选超过上限时跳过模糊匹配，只保留精确与关键属性")
    void skipsFuzzyWhenCandidateLimitExceeded() {
        MdmDedupService limited = new MdmDedupService(typeMapper, attributeMapper, instanceMapper,
                mock(OrgApi.class), 0.85, 1);
        MdInstance first = instance(1L, "M1", "螺丝m6", "ACTIVE", "{}");
        MdInstance second = instance(2L, "M2", "螺丝m69", "ACTIVE", "{}");
        when(instanceMapper.selectList(any())).thenReturn(List.of(first, second));
        List<DuplicateCandidateDTO> result = limited.detect(null,
                new DuplicateDetectCmd("material", null, null, "螺丝m8", null, true));
        assertThat(result).isEmpty();
    }

    @Test
    @DisplayName("非法查重参数与非法配置返回 25065")
    void rejectsInvalidQueryAndConfig() {
        assertInvalid(() -> service.detect(null, null), MdmErrorCode.MDM_DEDUP_QUERY_INVALID);
        assertInvalid(() -> service.detect(null, new DuplicateDetectCmd("material", null, " ", " ", null, false)),
                MdmErrorCode.MDM_DEDUP_QUERY_INVALID);
        MdmDedupService badThreshold = new MdmDedupService(typeMapper, attributeMapper, instanceMapper,
                mock(OrgApi.class), 0.4, 2000);
        assertInvalid(() -> badThreshold.detect(null,
                new DuplicateDetectCmd("material", null, null, "螺丝", null, false)),
                MdmErrorCode.MDM_DEDUP_QUERY_INVALID);
        MdmDedupService badLimit = new MdmDedupService(typeMapper, attributeMapper, instanceMapper,
                mock(OrgApi.class), 0.85, 0);
        assertInvalid(() -> badLimit.detect(null,
                new DuplicateDetectCmd("material", null, null, "螺丝", null, false)),
                MdmErrorCode.MDM_DEDUP_QUERY_INVALID);
    }

    @Test
    @DisplayName("以实例查重时取实例自身值作为查询输入，且目标不可见返回 25031")
    void usesInstanceAsQuerySource() {
        MdInstance self = instance(9L, "MAT9", "螺丝 M6", "ACTIVE", JsonUtils.toJson(attrs("A", "个")));
        MdInstance match = instance(1L, "MAT1", "螺丝 M6", "ACTIVE", "{}");
        when(instanceMapper.selectById(9L)).thenReturn(self);
        when(instanceMapper.selectList(any())).thenReturn(List.of(), List.of(match), List.of());
        List<DuplicateCandidateDTO> result = service.detect(null,
                new DuplicateDetectCmd("material", 9L, null, null, null, false));
        assertThat(result).hasSize(1);
        assertThat(result.get(0).instanceId()).isEqualTo(1L);

        MdInstance foreign = instance(10L, "MAT10", "外部", "ACTIVE", "{}");
        foreign.setVisibility("ORG");
        foreign.setOrgId(99L);
        when(instanceMapper.selectById(10L)).thenReturn(foreign);
        when(orgApi.subtreeIds(1L)).thenReturn(List.of(1L));
        assertInvalid(() -> service.detect(1L, new DuplicateDetectCmd("material", 10L, null, null, null, false)),
                MdmErrorCode.MDM_INSTANCE_NOT_FOUND);
    }

    @Test
    @DisplayName("组织服务失败返回 25092 而非空匹配")
    void rejectsWhenOrgServiceUnavailable() {
        when(orgApi.subtreeIds(88L)).thenThrow(new BusinessException(MdmErrorCode.MDM_TYPE_NOT_FOUND));
        assertInvalid(() -> service.detect(88L,
                new DuplicateDetectCmd("material", null, null, "螺丝", null, false)),
                MdmErrorCode.MDM_IAM_UNAVAILABLE);
    }

    private void assertInvalid(org.assertj.core.api.ThrowableAssert.ThrowingCallable action, MdmErrorCode code) {
        assertThatThrownBy(action).isInstanceOfSatisfying(BusinessException.class,
                e -> assertThat(e.getCode()).isEqualTo(code.getCode()));
    }
}
