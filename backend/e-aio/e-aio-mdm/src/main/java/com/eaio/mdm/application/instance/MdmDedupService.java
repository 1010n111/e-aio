package com.eaio.mdm.application.instance;

import java.util.ArrayList;
import java.util.Comparator;
import java.util.HashSet;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Set;

import com.baomidou.mybatisplus.core.conditions.query.LambdaQueryWrapper;
import com.eaio.common.exception.BusinessException;
import com.eaio.common.json.JsonUtils;
import com.eaio.iam.api.OrgApi;
import com.eaio.mdm.api.MdAttrDataType;
import com.eaio.mdm.api.MdInstanceStatus;
import com.eaio.mdm.api.MdVisibility;
import com.eaio.mdm.api.MdmErrorCode;
import com.eaio.mdm.api.dto.DuplicateCandidateDTO;
import com.eaio.mdm.api.dto.DuplicateDetectCmd;
import com.eaio.mdm.domain.config.MdAttribute;
import com.eaio.mdm.domain.config.MdType;
import com.eaio.mdm.domain.instance.MdInstance;
import com.eaio.mdm.infrastructure.persistence.mapper.MdAttributeMapper;
import com.eaio.mdm.infrastructure.persistence.mapper.MdInstanceMapper;
import com.eaio.mdm.infrastructure.persistence.mapper.MdTypeMapper;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.boot.autoconfigure.condition.ConditionalOnProperty;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

@Service
@ConditionalOnProperty(name = "spring.datasource.url")
public class MdmDedupService {

    private static final List<String> CANDIDATE_STATUSES = List.of(
            MdInstanceStatus.DRAFT.name(), MdInstanceStatus.PENDING.name(),
            MdInstanceStatus.ACTIVE.name(), MdInstanceStatus.DISABLED.name());
    private static final int MAX_RESULTS = 50;
    private static final int CODE_RANK = 4;
    private static final int NAME_RANK = 3;
    private static final int KEY_RANK = 2;
    private static final int FUZZY_RANK = 1;

    private final MdTypeMapper typeMapper;
    private final MdAttributeMapper attributeMapper;
    private final MdInstanceMapper instanceMapper;
    private final OrgApi orgApi;
    private final double threshold;
    private final int candidateLimit;

    public MdmDedupService(MdTypeMapper typeMapper, MdAttributeMapper attributeMapper,
            MdInstanceMapper instanceMapper, OrgApi orgApi,
            @Value("${eaio.mdm.dedup.threshold:0.85}") double threshold,
            @Value("${eaio.mdm.dedup.fuzzy-candidate-limit:2000}") int candidateLimit) {
        this.typeMapper = typeMapper;
        this.attributeMapper = attributeMapper;
        this.instanceMapper = instanceMapper;
        this.orgApi = orgApi;
        this.threshold = threshold;
        this.candidateLimit = candidateLimit;
    }

    @Transactional(readOnly = true)
    public List<DuplicateCandidateDTO> detect(Long orgId, DuplicateDetectCmd cmd) {
        if (cmd == null || threshold < 0.5 || threshold > 1.0 || candidateLimit < 1) {
            throw new BusinessException(MdmErrorCode.MDM_DEDUP_QUERY_INVALID);
        }
        MdType type = requireType(cmd.typeCode());
        MdInstance self = null;
        if (cmd.instanceId() != null) {
            self = instanceMapper.selectById(cmd.instanceId());
            if (self == null || !type.getId().equals(self.getTypeId()) || !visible(self, orgId)) {
                throw new BusinessException(MdmErrorCode.MDM_INSTANCE_NOT_FOUND);
            }
        }
        String code = trimToNull(cmd.code());
        String name = trimToNull(cmd.name());
        Map<String, Object> attributes = cmd.attributes() == null ? new LinkedHashMap<>()
                : new LinkedHashMap<>(cmd.attributes());
        if (self != null) {
            if (code == null) {
                code = trimToNull(self.getCode());
            }
            if (name == null) {
                name = trimToNull(self.getName());
            }
            if (attributes.isEmpty()) {
                attributes = parseAttrs(self.getAttrs());
            }
        }
        String normalizedName = MdmInstanceValidator.normalizeName(name);
        List<MdAttribute> definitions = attributeMapper.selectList(new LambdaQueryWrapper<MdAttribute>()
                .eq(MdAttribute::getTypeId, type.getId())
                .orderByAsc(MdAttribute::getSortOrder).orderByAsc(MdAttribute::getId));
        Map<String, MdAttribute> enabled = new LinkedHashMap<>();
        for (MdAttribute def : definitions) {
            if ("ENABLED".equals(def.getStatus())) {
                enabled.put(def.getAttrCode(), def);
            }
        }
        Map<String, String> keyValues = new LinkedHashMap<>();
        for (String keyCode : dedupKeys(type)) {
            MdAttribute def = enabled.get(keyCode);
            Object raw = attributes.get(keyCode);
            if (def == null || raw == null || (raw instanceof String s && s.isBlank())) {
                continue;
            }
            keyValues.put(keyCode, MdmInstanceValidator.normalizeUniqueValue(
                    MdAttrDataType.valueOf(def.getDataType()), raw));
        }
        if (code == null && normalizedName.isEmpty() && keyValues.isEmpty()) {
            throw new BusinessException(MdmErrorCode.MDM_DEDUP_QUERY_INVALID);
        }
        Map<Long, Candidate> matches = new LinkedHashMap<>();
        if (code != null) {
            List<MdInstance> rows = instanceMapper.selectList(scope(type, cmd.instanceId(), orgId)
                    .eq(MdInstance::getCode, code).last("LIMIT " + MAX_RESULTS));
            List<MdInstance> verified = new ArrayList<>();
            for (MdInstance row : rows) {
                if (code.equals(row.getCode())) {
                    verified.add(row);
                }
            }
            collect(matches, verified, "CODE", 1.0, CODE_RANK);
        }
        if (!normalizedName.isEmpty()) {
            List<MdInstance> rows = instanceMapper.selectList(scope(type, cmd.instanceId(), orgId)
                    .eq(MdInstance::getNameNorm, normalizedName).last("LIMIT " + MAX_RESULTS));
            List<MdInstance> verified = new ArrayList<>();
            for (MdInstance row : rows) {
                String rowName = row.getNameNorm() == null || row.getNameNorm().isEmpty()
                        ? MdmInstanceValidator.normalizeName(row.getName()) : row.getNameNorm();
                if (normalizedName.equals(rowName)) {
                    verified.add(row);
                }
            }
            collect(matches, verified, "NAME", 0.95, NAME_RANK);
        }
        if (!keyValues.isEmpty()) {
            LambdaQueryWrapper<MdInstance> keyWrapper = scope(type, cmd.instanceId(), orgId);
            applyKeys(keyWrapper, enabled, keyValues);
            List<MdInstance> rows = instanceMapper.selectList(keyWrapper.last("LIMIT " + MAX_RESULTS));
            List<MdInstance> verified = new ArrayList<>();
            for (MdInstance row : rows) {
                if (keysMatch(row, keyValues, enabled)) {
                    verified.add(row);
                }
            }
            collect(matches, verified, "KEYS", 0.90, KEY_RANK);
        }
        if (cmd.fuzzy() && !normalizedName.isEmpty()) {
            List<MdInstance> rows = instanceMapper.selectList(scope(type, cmd.instanceId(), orgId)
                    .orderByDesc(MdInstance::getUpdatedAt).orderByDesc(MdInstance::getId)
                    .last("LIMIT " + (candidateLimit + 1)));
            if (rows.size() <= candidateLimit) {
                for (MdInstance row : rows) {
                    String candidateName = row.getNameNorm();
                    if (candidateName == null || candidateName.isEmpty()) {
                        candidateName = MdmInstanceValidator.normalizeName(row.getName());
                    }
                    double score = bigramJaccard(normalizedName, candidateName);
                    if (score >= threshold) {
                        collect(matches, List.of(row), "FUZZY", score, FUZZY_RANK);
                    }
                }
            }
        }
        return matches.values().stream()
                .sorted(Comparator.comparingDouble(Candidate::score).reversed()
                        .thenComparing(Comparator.comparingInt(Candidate::rank).reversed())
                        .thenComparingLong(Candidate::instanceId))
                .limit(MAX_RESULTS)
                .map(item -> new DuplicateCandidateDTO(item.instanceId(), item.code(), item.name(),
                        item.matchedBy(), item.score(), MdInstanceStatus.valueOf(item.status())))
                .toList();
    }

    private LambdaQueryWrapper<MdInstance> scope(MdType type, Long excludeId, Long orgId) {
        LambdaQueryWrapper<MdInstance> wrapper = new LambdaQueryWrapper<MdInstance>()
                .eq(MdInstance::getTypeId, type.getId())
                .in(MdInstance::getStatus, CANDIDATE_STATUSES);
        if (excludeId != null) {
            wrapper.ne(MdInstance::getId, excludeId);
        }
        applyVisibility(wrapper, orgId);
        return wrapper;
    }

    private void applyVisibility(LambdaQueryWrapper<MdInstance> wrapper, Long orgId) {
        if (orgId == null) {
            return;
        }
        List<Long> subtreeIds = subtreeIds(orgId);
        wrapper.and(w -> {
            w.eq(MdInstance::getVisibility, MdVisibility.GLOBAL.name());
            if (!subtreeIds.isEmpty()) {
                w.or(o -> o.eq(MdInstance::getVisibility, MdVisibility.ORG.name())
                        .in(MdInstance::getOrgId, subtreeIds));
            }
        });
    }

    private void applyKeys(LambdaQueryWrapper<MdInstance> wrapper, Map<String, MdAttribute> enabled,
            Map<String, String> keyValues) {
        for (Map.Entry<String, String> entry : keyValues.entrySet()) {
            MdAttribute def = enabled.get(entry.getKey());
            if (Boolean.TRUE.equals(def.getUniqueFlag())) {
                wrapper.apply("EXISTS (SELECT 1 FROM eaio_mdm.md_instance_key k "
                        + "WHERE k.instance_id = eaio_mdm.md_instance.id AND k.attr_code = {0} "
                        + "AND k.value_norm = {1})", def.getAttrCode(), entry.getValue());
            } else {
                wrapper.apply("lower(regexp_replace(btrim(normalize(attrs ->> {0}, NFKC)), '\\s+', ' ', 'g')) = {1}",
                        def.getAttrCode(), entry.getValue());
            }
        }
    }

    private boolean keysMatch(MdInstance row, Map<String, String> keyValues, Map<String, MdAttribute> enabled) {
        Map<String, Object> attrs = parseAttrs(row.getAttrs());
        for (Map.Entry<String, String> entry : keyValues.entrySet()) {
            MdAttribute def = enabled.get(entry.getKey());
            Object raw = attrs.get(entry.getKey());
            if (raw == null || (raw instanceof String s && s.isBlank())) {
                return false;
            }
            String normalized = MdmInstanceValidator.normalizeUniqueValue(
                    MdAttrDataType.valueOf(def.getDataType()), raw);
            if (!entry.getValue().equals(normalized)) {
                return false;
            }
        }
        return true;
    }

    private void collect(Map<Long, Candidate> matches, List<MdInstance> rows, String matchedBy, double score,
            int rank) {
        for (MdInstance row : rows) {
            Candidate existing = matches.get(row.getId());
            if (existing == null || rank > existing.rank()
                    || (rank == existing.rank() && score > existing.score())) {
                matches.put(row.getId(), new Candidate(row.getId(), row.getCode(), row.getName(), matchedBy, score,
                        rank, row.getStatus()));
            }
        }
    }

    private boolean visible(MdInstance instance, Long orgId) {
        if (orgId == null) {
            return true;
        }
        if (MdVisibility.GLOBAL.name().equals(instance.getVisibility())) {
            return true;
        }
        if (instance.getOrgId() == null) {
            return false;
        }
        return subtreeIds(orgId).contains(instance.getOrgId());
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

    private List<String> dedupKeys(MdType type) {
        if (type.getDedupKeys() == null || type.getDedupKeys().isBlank()) {
            return List.of();
        }
        return JsonUtils.toList(type.getDedupKeys(), String.class);
    }

    private Map<String, Object> parseAttrs(String json) {
        if (json == null || json.isBlank()) {
            return new LinkedHashMap<>();
        }
        return new LinkedHashMap<>(JsonUtils.toMap(json));
    }

    private String trimToNull(String value) {
        if (value == null) {
            return null;
        }
        String trimmed = value.trim();
        return trimmed.isEmpty() ? null : trimmed;
    }

    public static double bigramJaccard(String left, String right) {
        String a = MdmInstanceValidator.normalizeName(left);
        String b = MdmInstanceValidator.normalizeName(right);
        Set<String> x = bigrams(a);
        Set<String> y = bigrams(b);
        if (x.isEmpty() || y.isEmpty()) {
            return 0.0;
        }
        Set<String> intersection = new HashSet<>(x);
        intersection.retainAll(y);
        Set<String> union = new HashSet<>(x);
        union.addAll(y);
        return (double) intersection.size() / union.size();
    }

    private static Set<String> bigrams(String value) {
        Set<String> result = new HashSet<>();
        if (value == null || value.isEmpty()) {
            return result;
        }
        if (value.length() == 1) {
            result.add(value);
            return result;
        }
        for (int i = 0; i < value.length() - 1; i++) {
            result.add(value.substring(i, i + 2));
        }
        return result;
    }

    private record Candidate(long instanceId, String code, String name, String matchedBy, double score, int rank,
                             String status) {
    }
}
