package com.eaio.mdm.application.quality;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyLong;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

import com.eaio.common.exception.BusinessException;
import com.eaio.iam.api.OrgApi;
import com.eaio.mdm.api.MdmErrorCode;
import com.eaio.mdm.api.dto.MdQualityReportDTO;
import com.eaio.mdm.domain.config.MdAttribute;
import com.eaio.mdm.domain.config.MdType;
import com.eaio.mdm.infrastructure.persistence.mapper.MdAttributeMapper;
import com.eaio.mdm.infrastructure.persistence.mapper.MdQualityMapper;
import com.eaio.mdm.infrastructure.persistence.mapper.MdTypeMapper;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;

class QualityReportTest {

    private MdTypeMapper typeMapper;
    private MdAttributeMapper attributeMapper;
    private MdQualityMapper qualityMapper;
    private OrgApi orgApi;
    private MdmQualityService service;

    @BeforeEach
    void setUp() {
        typeMapper = mock(MdTypeMapper.class);
        attributeMapper = mock(MdAttributeMapper.class);
        qualityMapper = mock(MdQualityMapper.class);
        orgApi = mock(OrgApi.class);
        service = new MdmQualityService(typeMapper, attributeMapper, qualityMapper, orgApi);
        MdType type = new MdType();
        type.setId(5L);
        type.setCode("material");
        when(typeMapper.selectOne(any())).thenReturn(type);
    }

    @Test
    @DisplayName("状态计数汇总、必填缺失与疑似重复组数来自各自查询")
    void reportAggregatesCountsRequiredMissingAndDuplicates() {
        when(qualityMapper.statusCounts(5L, null, null)).thenReturn(List.of(
                row("ACTIVE", 2), row("DISABLED", 1), row("DRAFT", 1), row("PENDING", 1),
                row("ARCHIVED", 1), row("MERGED", 1)));
        when(attributeMapper.selectList(any())).thenReturn(List.of(
                attribute("spec", true, "ENABLED"), attribute("unit", true, "ENABLED")));
        when(qualityMapper.missingRequired(5L, null, null, List.of("spec", "unit"))).thenReturn(3L);
        when(qualityMapper.duplicateGroups(5L, null, null)).thenReturn(2L);

        MdQualityReportDTO report = service.qualityReport("material", null);

        assertThat(report.typeCode()).isEqualTo("material");
        assertThat(report.total()).isEqualTo(7);
        assertThat(report.active()).isEqualTo(2);
        assertThat(report.disabled()).isEqualTo(1);
        assertThat(report.draft()).isEqualTo(1);
        assertThat(report.pending()).isEqualTo(1);
        assertThat(report.archived()).isEqualTo(1);
        assertThat(report.merged()).isEqualTo(1);
        assertThat(report.missingRequired()).isEqualTo(3);
        assertThat(report.duplicateCandidates()).isEqualTo(2);
        assertThat(report.generatedAt()).isNotNull();
        verify(qualityMapper).missingRequired(5L, null, null, List.of("spec", "unit"));
        verify(orgApi, never()).subtreeIds(anyLong());
    }

    @Test
    @DisplayName("指定组织时按组织子树范围统计")
    void reportRestrictsToOrgSubtree() {
        when(orgApi.subtreeIds(20L)).thenReturn(List.of(20L, 21L));
        when(qualityMapper.statusCounts(5L, 20L, List.of(20L, 21L))).thenReturn(List.of(row("ACTIVE", 4)));
        when(attributeMapper.selectList(any())).thenReturn(List.of(attribute("spec", true, "ENABLED")));
        when(qualityMapper.missingRequired(5L, 20L, List.of(20L, 21L), List.of("spec"))).thenReturn(1L);
        when(qualityMapper.duplicateGroups(5L, 20L, List.of(20L, 21L))).thenReturn(1L);

        MdQualityReportDTO report = service.qualityReport("material", 20L);

        assertThat(report.total()).isEqualTo(4);
        assertThat(report.active()).isEqualTo(4);
        assertThat(report.missingRequired()).isEqualTo(1);
        assertThat(report.duplicateCandidates()).isEqualTo(1);
        verify(qualityMapper).statusCounts(5L, 20L, List.of(20L, 21L));
        verify(qualityMapper).duplicateGroups(5L, 20L, List.of(20L, 21L));
    }

    @Test
    @DisplayName("组织子树解析失败时按仅全局可见统计")
    void reportFallsBackToGlobalOnlyWhenSubtreeFails() {
        when(orgApi.subtreeIds(99L)).thenThrow(new BusinessException(MdmErrorCode.MDM_TYPE_NOT_FOUND));
        when(qualityMapper.statusCounts(5L, 99L, List.of())).thenReturn(List.of(row("ACTIVE", 1)));
        when(attributeMapper.selectList(any())).thenReturn(List.of());
        when(qualityMapper.duplicateGroups(5L, 99L, List.of())).thenReturn(0L);

        MdQualityReportDTO report = service.qualityReport("material", 99L);

        assertThat(report.total()).isEqualTo(1);
        assertThat(report.missingRequired()).isZero();
        verify(qualityMapper, never()).missingRequired(anyLong(), any(), any(), any());
    }

    @Test
    @DisplayName("无启用必填属性时缺失计数为零且不查询实例")
    void reportSkipsMissingRequiredWhenNoRequiredAttributes() {
        when(qualityMapper.statusCounts(5L, null, null)).thenReturn(List.of());
        when(attributeMapper.selectList(any())).thenReturn(List.of());
        when(qualityMapper.duplicateGroups(5L, null, null)).thenReturn(0L);

        MdQualityReportDTO report = service.qualityReport("material", null);

        assertThat(report.total()).isZero();
        assertThat(report.missingRequired()).isZero();
        verify(qualityMapper, never()).missingRequired(anyLong(), any(), any(), any());
    }

    @Test
    @DisplayName("未知类型返回 25001")
    void reportRejectsUnknownType() {
        when(typeMapper.selectOne(any())).thenReturn(null);

        assertThatThrownBy(() -> service.qualityReport("missing", null))
                .isInstanceOfSatisfying(BusinessException.class,
                        e -> assertThat(e.getCode()).isEqualTo(MdmErrorCode.MDM_TYPE_NOT_FOUND.getCode()));
        verify(qualityMapper, never()).statusCounts(anyLong(), any(), any());
    }

    private static Map<String, Object> row(String status, long count) {
        Map<String, Object> row = new LinkedHashMap<>();
        row.put("status", status);
        row.put("cnt", count);
        return row;
    }

    private static MdAttribute attribute(String code, boolean required, String status) {
        MdAttribute attribute = new MdAttribute();
        attribute.setAttrCode(code);
        attribute.setRequired(required);
        attribute.setStatus(status);
        return attribute;
    }
}
