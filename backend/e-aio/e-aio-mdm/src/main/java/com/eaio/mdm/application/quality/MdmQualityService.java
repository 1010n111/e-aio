package com.eaio.mdm.application.quality;

import java.time.Instant;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

import com.baomidou.mybatisplus.core.conditions.query.LambdaQueryWrapper;
import com.eaio.common.exception.BusinessException;
import com.eaio.iam.api.OrgApi;
import com.eaio.mdm.api.MdInstanceStatus;
import com.eaio.mdm.api.MdQualityApi;
import com.eaio.mdm.api.MdmErrorCode;
import com.eaio.mdm.api.dto.MdQualityReportDTO;
import com.eaio.mdm.domain.config.MdAttribute;
import com.eaio.mdm.domain.config.MdType;
import com.eaio.mdm.infrastructure.persistence.mapper.MdAttributeMapper;
import com.eaio.mdm.infrastructure.persistence.mapper.MdQualityMapper;
import com.eaio.mdm.infrastructure.persistence.mapper.MdTypeMapper;
import org.springframework.boot.autoconfigure.condition.ConditionalOnProperty;
import org.springframework.stereotype.Service;

@Service
@ConditionalOnProperty(name = "spring.datasource.url")
public class MdmQualityService implements MdQualityApi {

    private final MdTypeMapper typeMapper;
    private final MdAttributeMapper attributeMapper;
    private final MdQualityMapper qualityMapper;
    private final OrgApi orgApi;

    public MdmQualityService(MdTypeMapper typeMapper, MdAttributeMapper attributeMapper,
            MdQualityMapper qualityMapper, OrgApi orgApi) {
        this.typeMapper = typeMapper;
        this.attributeMapper = attributeMapper;
        this.qualityMapper = qualityMapper;
        this.orgApi = orgApi;
    }

    @Override
    public MdQualityReportDTO qualityReport(String typeCode, Long orgId) {
        MdType type = requireType(typeCode);
        List<Long> subtreeIds = orgId == null ? null : subtreeIds(orgId);
        Map<String, Long> counts = new LinkedHashMap<>();
        for (Map<String, Object> row : qualityMapper.statusCounts(type.getId(), orgId, subtreeIds)) {
            counts.put(String.valueOf(row.get("status")), ((Number) row.get("cnt")).longValue());
        }
        long total = counts.values().stream().mapToLong(Long::longValue).sum();
        List<String> requiredKeys = attributeMapper.selectList(new LambdaQueryWrapper<MdAttribute>()
                .eq(MdAttribute::getTypeId, type.getId())
                .eq(MdAttribute::getStatus, "ENABLED")
                .eq(MdAttribute::getRequired, true)
                .orderByAsc(MdAttribute::getSortOrder).orderByAsc(MdAttribute::getId))
                .stream().map(MdAttribute::getAttrCode).toList();
        long missingRequired = requiredKeys.isEmpty() ? 0L
                : qualityMapper.missingRequired(type.getId(), orgId, subtreeIds, requiredKeys);
        long duplicateCandidates = qualityMapper.duplicateGroups(type.getId(), orgId, subtreeIds);
        return new MdQualityReportDTO(type.getCode(), total,
                count(counts, MdInstanceStatus.ACTIVE), count(counts, MdInstanceStatus.DISABLED),
                count(counts, MdInstanceStatus.DRAFT), count(counts, MdInstanceStatus.PENDING),
                count(counts, MdInstanceStatus.ARCHIVED), count(counts, MdInstanceStatus.MERGED),
                missingRequired, duplicateCandidates, Instant.now());
    }

    private long count(Map<String, Long> counts, MdInstanceStatus status) {
        return counts.getOrDefault(status.name(), 0L);
    }

    private List<Long> subtreeIds(Long orgId) {
        try {
            List<Long> ids = orgApi.subtreeIds(orgId);
            return ids == null ? List.of() : ids;
        } catch (RuntimeException e) {
            throw new BusinessException(MdmErrorCode.MDM_IAM_UNAVAILABLE);
        }
    }

    private MdType requireType(String typeCode) {
        String code = typeCode == null ? null : typeCode.trim();
        MdType type = code == null || code.isEmpty() ? null : typeMapper.selectOne(
                new LambdaQueryWrapper<MdType>().eq(MdType::getCode, code));
        if (type == null) {
            throw new BusinessException(MdmErrorCode.MDM_TYPE_NOT_FOUND);
        }
        return type;
    }
}
