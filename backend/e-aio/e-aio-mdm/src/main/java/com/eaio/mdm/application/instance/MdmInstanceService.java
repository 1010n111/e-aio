package com.eaio.mdm.application.instance;

import java.time.Instant;
import java.time.LocalDate;
import java.util.ArrayList;
import java.util.Collection;
import java.util.LinkedHashMap;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Map;
import java.util.Optional;

import com.baomidou.mybatisplus.core.conditions.query.LambdaQueryWrapper;
import com.baomidou.mybatisplus.core.conditions.update.LambdaUpdateWrapper;
import com.baomidou.mybatisplus.extension.plugins.pagination.Page;
import com.eaio.audit.api.AuditAction;
import com.eaio.audit.api.AuditLog;
import com.eaio.audit.api.AuditMode;
import com.eaio.common.api.ErrorCode;
import com.eaio.common.api.PageResult;
import com.eaio.common.exception.BusinessException;
import com.eaio.common.id.IdGenerator;
import com.eaio.common.json.JsonUtils;
import com.eaio.iam.api.OrgApi;
import com.eaio.iam.api.TenantCtxProvider;
import com.eaio.iam.api.dto.TenantContext;
import com.eaio.mdm.api.MaintainScope;
import com.eaio.mdm.api.MdAttrDataType;
import com.eaio.mdm.api.MdChangeType;
import com.eaio.mdm.api.MdInstanceStatus;
import com.eaio.mdm.api.MdOperation;
import com.eaio.mdm.api.MdVisibility;
import com.eaio.mdm.api.MasterDataApi;
import com.eaio.mdm.api.MdmErrorCode;
import com.eaio.mdm.api.dto.DuplicateCandidateDTO;
import com.eaio.mdm.api.dto.DuplicateDetectCmd;
import com.eaio.mdm.api.dto.MasterDataCreateCmd;
import com.eaio.mdm.api.dto.MasterDataDTO;
import com.eaio.mdm.api.dto.MasterDataHistoryDTO;
import com.eaio.mdm.api.dto.MasterDataMergeCmd;
import com.eaio.mdm.api.dto.MasterDataMergeResultDTO;
import com.eaio.mdm.api.dto.MasterDataQuery;
import com.eaio.mdm.api.dto.MasterDataUpdateCmd;
import com.eaio.mdm.api.dto.MasterDataUpdateResultDTO;
import com.eaio.mdm.application.change.MdmChangeWriter;
import com.eaio.mdm.application.config.MdmCodeGenerator;
import com.eaio.mdm.application.event.MdmEventPublisher;
import com.eaio.mdm.domain.config.MdAttribute;
import com.eaio.mdm.domain.config.MdCategory;
import com.eaio.mdm.domain.config.MdType;
import com.eaio.mdm.domain.instance.MdChange;
import com.eaio.mdm.domain.instance.MdChangeLog;
import com.eaio.mdm.domain.instance.MdInstance;
import com.eaio.mdm.domain.instance.MdInstanceAlias;
import com.eaio.mdm.domain.instance.MdInstanceKey;
import com.eaio.mdm.infrastructure.persistence.mapper.MdAttributeMapper;
import com.eaio.mdm.infrastructure.persistence.mapper.MdCategoryMapper;
import com.eaio.mdm.infrastructure.persistence.mapper.MdChangeLogMapper;
import com.eaio.mdm.infrastructure.persistence.mapper.MdInstanceKeyMapper;
import com.eaio.mdm.infrastructure.persistence.mapper.MdInstanceAliasMapper;
import com.eaio.mdm.infrastructure.persistence.mapper.MdInstanceMapper;
import com.eaio.mdm.infrastructure.persistence.mapper.MdTypeMapper;
import org.slf4j.MDC;
import org.springframework.boot.autoconfigure.condition.ConditionalOnProperty;
import org.springframework.dao.DuplicateKeyException;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

@Service
@ConditionalOnProperty(name = "spring.datasource.url")
public class MdmInstanceService implements MasterDataApi {

    private static final String STATUS_DRAFT = MdInstanceStatus.DRAFT.name();

    private final MdTypeMapper typeMapper;
    private final MdAttributeMapper attributeMapper;
    private final MdCategoryMapper categoryMapper;
    private final MdInstanceMapper instanceMapper;
    private final MdInstanceKeyMapper keyMapper;
    private final MdInstanceAliasMapper aliasMapper;
    private final MdChangeLogMapper changeLogMapper;
    private final MdmCodeGenerator codeGenerator;
    private final IdGenerator idGenerator;
    private final TenantCtxProvider tenantCtxProvider;
    private final OrgApi orgApi;
    private final MdmChangeWriter changeWriter;
    private final MdmDedupService dedupService;
    private final MdmEventPublisher eventPublisher;

    public MdmInstanceService(MdTypeMapper typeMapper, MdAttributeMapper attributeMapper,
            MdCategoryMapper categoryMapper, MdInstanceMapper instanceMapper, MdInstanceKeyMapper keyMapper,
            MdInstanceAliasMapper aliasMapper, MdChangeLogMapper changeLogMapper, MdmCodeGenerator codeGenerator,
            IdGenerator idGenerator, TenantCtxProvider tenantCtxProvider, OrgApi orgApi,
            MdmChangeWriter changeWriter, MdmDedupService dedupService, MdmEventPublisher eventPublisher) {
        this.typeMapper = typeMapper;
        this.attributeMapper = attributeMapper;
        this.categoryMapper = categoryMapper;
        this.instanceMapper = instanceMapper;
        this.keyMapper = keyMapper;
        this.aliasMapper = aliasMapper;
        this.changeLogMapper = changeLogMapper;
        this.codeGenerator = codeGenerator;
        this.idGenerator = idGenerator;
        this.tenantCtxProvider = tenantCtxProvider;
        this.orgApi = orgApi;
        this.changeWriter = changeWriter;
        this.dedupService = dedupService;
        this.eventPublisher = eventPublisher;
    }

    @Transactional(readOnly = true)
    public PageResult<MasterDataDTO> getPage(MasterDataQuery query) {
        return getPage(tenantCtxProvider.currentOrgId().orElse(null), query);
    }

    @Override
    @Transactional(readOnly = true)
    public PageResult<MasterDataDTO> getPage(Long orgId, MasterDataQuery query) {
        int pageNum = query == null || query.pageNum() <= 0 ? 1 : query.pageNum();
        int pageSize = MdmQueryRules.pageSize(query == null ? null : query.pageSize());
        LambdaQueryWrapper<MdInstance> wrapper = new LambdaQueryWrapper<>();
        MdType type = null;
        if (query != null && query.typeCode() != null && !query.typeCode().isBlank()) {
            type = requireType(query.typeCode());
            wrapper.eq(MdInstance::getTypeId, type.getId());
        }
        if (query != null) {
            if (query.code() != null && !query.code().isBlank()) {
                wrapper.eq(MdInstance::getCode, query.code().trim());
            }
            if (query.keyword() != null && !query.keyword().isBlank()) {
                String pattern = "%" + MdmQueryRules.escapeLike(query.keyword().trim()) + "%";
                wrapper.apply("(code ILIKE {0} ESCAPE '\\' OR name ILIKE {0} ESCAPE '\\')", pattern);
            }
            if (query.status() != null) {
                wrapper.eq(MdInstance::getStatus, query.status().name());
            }
            if (query.categoryId() != null) {
                MdCategory category = categoryMapper.selectById(query.categoryId());
                if (category == null) {
                    throw new BusinessException(MdmErrorCode.MDM_CATEGORY_NOT_FOUND);
                }
                if (type != null && !type.getId().equals(category.getTypeId())) {
                    throw new BusinessException(MdmErrorCode.MDM_CATEGORY_TYPE_MISMATCH);
                }
                List<Long> categoryIds = categoryMapper.selectList(new LambdaQueryWrapper<MdCategory>()
                                .eq(MdCategory::getTypeId, category.getTypeId())).stream()
                        .filter(item -> item.getPath() != null && category.getPath() != null
                                && item.getPath().startsWith(category.getPath()))
                        .map(MdCategory::getId).toList();
                if (categoryIds.isEmpty()) {
                    return PageResult.empty(pageNum, pageSize);
                }
                wrapper.in(MdInstance::getCategoryId, categoryIds);
            }
            applyAttrFilters(wrapper, type, query.attrFilters());
        }
        applyVisibility(wrapper, orgId);
        applySort(wrapper, query == null ? null : query.sortBy(), query == null ? null : query.sortOrder());
        Page<MdInstance> page = instanceMapper.selectPage(new Page<>(pageNum, pageSize), wrapper);
        return PageResult.from(pageNum, pageSize, page.getTotal(),
                page.getRecords().stream().map(this::toDto).toList());
    }

    @Transactional(readOnly = true)
    public MasterDataDTO get(long id) {
        return get(tenantCtxProvider.currentOrgId().orElse(null), id);
    }

    @Override
    @Transactional(readOnly = true)
    public MasterDataDTO get(Long orgId, Long instanceId) {
        if (instanceId == null) {
            throw new BusinessException(MdmErrorCode.MDM_INSTANCE_NOT_FOUND);
        }
        MdInstance instance = instanceMapper.selectById(instanceId);
        if (instance == null || !visible(instance, orgId)) {
            throw new BusinessException(MdmErrorCode.MDM_INSTANCE_NOT_FOUND);
        }
        return toDto(instance);
    }

    @Override
    @Transactional(readOnly = true)
    public Optional<MasterDataDTO> getActive(Long orgId, String typeCode, Long instanceId) {
        MdType type = findType(typeCode);
        if (type == null || instanceId == null) {
            return Optional.empty();
        }
        MdInstance instance = instanceMapper.selectById(instanceId);
        if (instance == null || !type.getId().equals(instance.getTypeId())) {
            return Optional.empty();
        }
        MdInstance active = resolveAlias(instance);
        if (active == null || !MdInstanceStatus.ACTIVE.name().equals(active.getStatus())
                || !type.getId().equals(active.getTypeId()) || !visible(active, orgId)) {
            return Optional.empty();
        }
        return Optional.of(toDto(active));
    }

    @Override
    @Transactional(readOnly = true)
    public Optional<MasterDataDTO> getActiveByCode(Long orgId, String typeCode, String code) {
        MdType type = findType(typeCode);
        String value = code == null ? null : code.trim();
        if (type == null || value == null || value.isEmpty()) {
            return Optional.empty();
        }
        List<MdInstance> candidates = instanceMapper.selectList(new LambdaQueryWrapper<MdInstance>()
                .eq(MdInstance::getTypeId, type.getId()).eq(MdInstance::getCode, value));
        for (MdInstance candidate : candidates) {
            MdInstance active = resolveAlias(candidate);
            if (active != null && MdInstanceStatus.ACTIVE.name().equals(active.getStatus())
                    && visible(active, orgId)) {
                return Optional.of(toDto(active));
            }
        }
        return Optional.empty();
    }

    @Override
    @Transactional(readOnly = true)
    public List<MasterDataDTO> batchGetActive(Long orgId, String typeCode, Collection<Long> instanceIds) {
        MdType type = findType(typeCode);
        if (type == null || instanceIds == null || instanceIds.isEmpty()) {
            return List.of();
        }
        Map<Long, MasterDataDTO> resolved = new LinkedHashMap<>();
        for (Long instanceId : new LinkedHashSet<>(instanceIds)) {
            if (instanceId == null || resolved.containsKey(instanceId)) {
                continue;
            }
            MdInstance instance = instanceMapper.selectById(instanceId);
            if (instance == null || !type.getId().equals(instance.getTypeId())) {
                continue;
            }
            MdInstance active = resolveAlias(instance);
            if (active == null || !MdInstanceStatus.ACTIVE.name().equals(active.getStatus())
                    || !type.getId().equals(active.getTypeId()) || !visible(active, orgId)) {
                continue;
            }
            resolved.putIfAbsent(active.getId(), toDto(active));
        }
        return List.copyOf(resolved.values());
    }

    @Override
    @Transactional(readOnly = true)
    public List<MasterDataDTO> listActive(Long orgId, String typeCode) {
        MdType type = findType(typeCode);
        if (type == null) {
            return List.of();
        }
        LambdaQueryWrapper<MdInstance> wrapper = new LambdaQueryWrapper<MdInstance>()
                .eq(MdInstance::getTypeId, type.getId())
                .eq(MdInstance::getStatus, MdInstanceStatus.ACTIVE.name())
                .orderByAsc(MdInstance::getCode).orderByAsc(MdInstance::getId);
        applyVisibility(wrapper, orgId);
        return instanceMapper.selectList(wrapper).stream().map(this::toDto).toList();
    }

    private MdType findType(String typeCode) {
        String code = typeCode == null ? null : typeCode.trim();
        if (code == null || code.isEmpty()) {
            return null;
        }
        return typeMapper.selectOne(new LambdaQueryWrapper<MdType>().eq(MdType::getCode, code));
    }

    private MdInstance resolveAlias(MdInstance instance) {
        MdInstance current = instance;
        for (int hop = 0; hop < 5; hop++) {
            if (!MdInstanceStatus.MERGED.name().equals(current.getStatus())) {
                return current;
            }
            MdInstanceAlias alias = aliasMapper.selectOne(new LambdaQueryWrapper<MdInstanceAlias>()
                    .eq(MdInstanceAlias::getOldInstanceId, current.getId()));
            if (alias == null || alias.getNewInstanceId() == null) {
                return null;
            }
            current = instanceMapper.selectById(alias.getNewInstanceId());
            if (current == null) {
                return null;
            }
        }
        return MdInstanceStatus.MERGED.name().equals(current.getStatus()) ? null : current;
    }

    private Long mergedIntoIdOf(MdInstance instance) {
        if (!MdInstanceStatus.MERGED.name().equals(instance.getStatus())) {
            return null;
        }
        MdInstanceAlias alias = aliasMapper.selectOne(new LambdaQueryWrapper<MdInstanceAlias>()
                .eq(MdInstanceAlias::getOldInstanceId, instance.getId()));
        return alias == null ? null : alias.getNewInstanceId();
    }

    @Transactional(readOnly = true)
    public List<MasterDataHistoryDTO> history(long instanceId) {
        return history(tenantCtxProvider.currentOrgId().orElse(null), instanceId);
    }

    @Override
    @Transactional(readOnly = true)
    public List<MasterDataHistoryDTO> history(Long orgId, Long instanceId) {
        if (instanceId == null) {
            throw new BusinessException(MdmErrorCode.MDM_INSTANCE_NOT_FOUND);
        }
        MdInstance instance = instanceMapper.selectById(instanceId);
        if (instance == null || !visible(instance, orgId)) {
            throw new BusinessException(MdmErrorCode.MDM_INSTANCE_NOT_FOUND);
        }
        List<MdAttribute> definitions = definitions(instance.getTypeId());
        List<MdChangeLog> logs = changeLogMapper.selectList(new LambdaQueryWrapper<MdChangeLog>()
                .eq(MdChangeLog::getInstanceId, instanceId)
                .orderByDesc(MdChangeLog::getCreatedAt)
                .orderByDesc(MdChangeLog::getId)
                .last("LIMIT 200"));
        return logs.stream().map(log -> new MasterDataHistoryDTO(log.getId(), log.getInstanceId(),
                log.getChangeType(), parseSnapshot(log.getBeforeJson(), definitions),
                parseSnapshot(log.getAfterJson(), definitions), log.getOperatorId(), log.getReason(),
                log.getCreatedAt())).toList();
    }

    @Transactional(readOnly = true)
    public MasterDataDTO maskSensitive(MasterDataDTO dto) {
        List<MdAttribute> definitions = definitions(dto.typeCode());
        Map<String, Object> masked = MdmInstanceValidator.mask(dto.attributes(), definitions);
        return new MasterDataDTO(dto.id(), dto.typeCode(), dto.code(), dto.name(), dto.categoryId(), dto.orgId(),
                dto.visibility(), dto.status(), masked, dto.version(), dto.effectiveAt(), dto.updatedAt(),
                dto.mergedIntoId());
    }

    @Override
    public List<DuplicateCandidateDTO> detectDuplicates(Long orgId, DuplicateDetectCmd cmd) {
        return dedupService.detect(orgId, cmd);
    }

    @Transactional(readOnly = true)
    public List<DuplicateCandidateDTO> detectDuplicates(DuplicateDetectCmd cmd) {
        return dedupService.detect(tenantCtxProvider.currentOrgId().orElse(null), cmd);
    }

    @Override
    @Transactional(rollbackFor = Exception.class)
    @AuditLog(module = "mdm", action = AuditAction.UPDATE, mode = AuditMode.ASYNC,
            objectType = "mdm_instance", objectId = "#p0.survivorId().toString()", captureBefore = true,
            captureAfter = true, summary = "合并主数据实例")
    public MasterDataMergeResultDTO merge(MasterDataMergeCmd cmd) {
        if (cmd == null || cmd.survivorId() == null || cmd.mergedIds() == null || cmd.mergedIds().isEmpty()
                || cmd.reason() == null || cmd.reason().isBlank()) {
            throw new BusinessException(ErrorCode.PARAM_INVALID, "合并命令不完整");
        }
        Long survivorId = cmd.survivorId();
        LinkedHashSet<Long> mergedIds = new LinkedHashSet<>();
        for (Long id : cmd.mergedIds()) {
            if (id == null) {
                throw new BusinessException(ErrorCode.PARAM_INVALID, "被合并实例 ID 不能为空");
            }
            if (id.equals(survivorId)) {
                throw new BusinessException(MdmErrorCode.MDM_MERGE_SELF);
            }
            mergedIds.add(id);
        }
        TenantContext ctx = tenantCtxProvider.require();
        Long curOrgId = ctx.orgId();
        MdInstance provisional = requireVisible(survivorId);
        List<MdInstance> provisionalMerged = new ArrayList<>();
        for (Long id : mergedIds) {
            provisionalMerged.add(requireVisible(id));
        }
        MdType type = requireType(provisional.getTypeCode());
        checkMaintain(type, provisional.getOrgId(), curOrgId);
        for (MdInstance item : provisionalMerged) {
            checkMaintain(type, item.getOrgId(), curOrgId);
        }
        List<Long> idsToLock = new ArrayList<>();
        idsToLock.add(survivorId);
        idsToLock.addAll(mergedIds);
        idsToLock.sort(Long::compareTo);
        List<MdInstance> lockedRows = instanceMapper.selectList(new LambdaQueryWrapper<MdInstance>()
                .in(MdInstance::getId, idsToLock).orderByAsc(MdInstance::getId).last("FOR UPDATE"));
        Map<Long, MdInstance> locked = new LinkedHashMap<>();
        for (MdInstance row : lockedRows) {
            locked.put(row.getId(), row);
        }
        MdInstance survivor = locked.get(survivorId);
        if (survivor == null) {
            throw new BusinessException(MdmErrorCode.MDM_INSTANCE_NOT_FOUND);
        }
        List<MdInstance> merged = new ArrayList<>();
        for (Long id : mergedIds) {
            MdInstance row = locked.get(id);
            if (row == null) {
                throw new BusinessException(MdmErrorCode.MDM_INSTANCE_NOT_FOUND);
            }
            merged.add(row);
        }
        requireMergeable(type, survivor, merged);
        Map<Long, Long> aliasMap = new LinkedHashMap<>();
        for (Long id : mergedIds) {
            aliasMap.put(id, survivorId);
        }
        if (Boolean.TRUE.equals(type.getApprovalRequired())) {
            Map<String, Object> before = new LinkedHashMap<>();
            before.put("survivorId", survivorId);
            before.put("mergedIds", List.copyOf(mergedIds));
            before.put("survivorSnapshot", snapshotMap(survivor, parseAttrs(survivor.getAttrs()),
                    survivor.getStatus(), survivor.getVersion()));
            Map<String, Object> after = new LinkedHashMap<>();
            after.put("survivorId", survivorId);
            after.put("mergedIds", List.copyOf(mergedIds));
            after.put("copyAttributes", cmd.copyAttributes());
            after.put("aliasMap", aliasMap);
            MdChange change = changeWriter.submit(survivor, MdChangeType.MERGE, before, after,
                    survivor.getVersion(), cmd.reason(), ctx);
            return new MasterDataMergeResultDTO(survivorId, List.copyOf(mergedIds), aliasMap, change.getId(), false);
        }
        executeMerge(type, survivor, merged, cmd.copyAttributes(), cmd.reason(), ctx.userId(), Instant.now());
        return new MasterDataMergeResultDTO(survivorId, List.copyOf(mergedIds), aliasMap, null, true);
    }

    public void applyMergeChange(MdChange change, long operatorId, Instant now) {
        if (change == null || change.getAfterJson() == null) {
            throw new BusinessException(MdmErrorCode.MDM_CHANGE_APPLY_FAILED);
        }
        Map<String, Object> after = JsonUtils.toMap(change.getAfterJson());
        Long survivorId = toLong(after.get("survivorId"));
        List<Long> mergedIds = toLongList(after.get("mergedIds"));
        boolean copyAttributes = Boolean.TRUE.equals(after.get("copyAttributes"));
        if (survivorId == null || mergedIds.isEmpty()) {
            throw new BusinessException(MdmErrorCode.MDM_CHANGE_APPLY_FAILED);
        }
        List<Long> ids = new ArrayList<>();
        ids.add(survivorId);
        ids.addAll(mergedIds);
        ids.sort(Long::compareTo);
        List<MdInstance> lockedRows = instanceMapper.selectList(new LambdaQueryWrapper<MdInstance>()
                .in(MdInstance::getId, ids).orderByAsc(MdInstance::getId).last("FOR UPDATE"));
        Map<Long, MdInstance> locked = new LinkedHashMap<>();
        for (MdInstance row : lockedRows) {
            locked.put(row.getId(), row);
        }
        MdInstance survivor = locked.get(survivorId);
        if (survivor == null || !MdInstanceStatus.ACTIVE.name().equals(survivor.getStatus())
                || change.getVersion() == null || !change.getVersion().equals(survivor.getVersion())) {
            throw new BusinessException(MdmErrorCode.MDM_CHANGE_APPLY_FAILED);
        }
        List<MdInstance> merged = new ArrayList<>();
        for (Long id : mergedIds) {
            MdInstance row = locked.get(id);
            if (row == null) {
                throw new BusinessException(MdmErrorCode.MDM_CHANGE_APPLY_FAILED);
            }
            merged.add(row);
        }
        MdType type = requireType(survivor.getTypeCode());
        try {
            requireMergeable(type, survivor, merged);
        } catch (BusinessException e) {
            throw new BusinessException(MdmErrorCode.MDM_CHANGE_APPLY_FAILED);
        }
        executeMerge(type, survivor, merged, copyAttributes, change.getReason(), operatorId, now);
    }

    private void requireMergeable(MdType type, MdInstance survivor, List<MdInstance> merged) {
        if (MdInstanceStatus.MERGED.name().equals(survivor.getStatus())) {
            throw new BusinessException(MdmErrorCode.MDM_MERGE_ALREADY_MERGED);
        }
        if (!MdInstanceStatus.ACTIVE.name().equals(survivor.getStatus())) {
            throw new BusinessException(MdmErrorCode.MDM_MERGE_SURVIVOR_NOT_ACTIVE);
        }
        if (!type.getId().equals(survivor.getTypeId())) {
            throw new BusinessException(MdmErrorCode.MDM_MERGE_STATUS_INVALID);
        }
        for (MdInstance item : merged) {
            if (MdInstanceStatus.MERGED.name().equals(item.getStatus())) {
                throw new BusinessException(MdmErrorCode.MDM_MERGE_ALREADY_MERGED);
            }
            if (!MdInstanceStatus.ACTIVE.name().equals(item.getStatus())
                    || !type.getId().equals(item.getTypeId())) {
                throw new BusinessException(MdmErrorCode.MDM_MERGE_STATUS_INVALID);
            }
        }
    }

    private void executeMerge(MdType type, MdInstance survivor, List<MdInstance> merged, boolean copyAttributes,
            String reason, long operatorId, Instant now) {
        List<MdAttribute> definitions = definitions(type.getId());
        Map<String, Object> survivorAttrs = parseAttrs(survivor.getAttrs());
        Map<String, Object> survivorBeforeAttrs = new LinkedHashMap<>(survivorAttrs);
        int survivorBeforeVersion = survivor.getVersion();
        Map<Long, Map<String, Object>> mergedBeforeAttrs = new LinkedHashMap<>();
        Map<Long, Integer> mergedBeforeVersions = new LinkedHashMap<>();
        for (MdInstance item : merged) {
            mergedBeforeAttrs.put(item.getId(), parseAttrs(item.getAttrs()));
            mergedBeforeVersions.put(item.getId(), item.getVersion());
        }
        if (copyAttributes) {
            for (MdInstance item : merged) {
                for (Map.Entry<String, Object> entry : mergedBeforeAttrs.get(item.getId()).entrySet()) {
                    if (isMissing(survivorAttrs.get(entry.getKey())) && !isMissing(entry.getValue())) {
                        survivorAttrs.put(entry.getKey(), entry.getValue());
                    }
                }
            }
        }
        for (MdInstance item : merged) {
            item.setStatus(MdInstanceStatus.MERGED.name());
            item.setUpdatedAt(now);
            item.setUpdatedBy(operatorId);
            if (instanceMapper.updateById(item) != 1) {
                throw new BusinessException(MdmErrorCode.MDM_VERSION_CONFLICT);
            }
        }
        survivor.setAttrs(JsonUtils.toJson(survivorAttrs));
        survivor.setUpdatedAt(now);
        survivor.setUpdatedBy(operatorId);
        if (instanceMapper.updateById(survivor) != 1) {
            throw new BusinessException(MdmErrorCode.MDM_VERSION_CONFLICT);
        }
        for (MdInstance item : merged) {
            keyMapper.delete(new LambdaQueryWrapper<MdInstanceKey>().eq(MdInstanceKey::getInstanceId, item.getId()));
        }
        if (copyAttributes) {
            keyMapper.delete(new LambdaQueryWrapper<MdInstanceKey>()
                    .eq(MdInstanceKey::getInstanceId, survivor.getId()));
            insertKeysSkipConflict(survivor, definitions, survivorAttrs, now);
        }
        for (MdInstance item : merged) {
            aliasMapper.update(null, new LambdaUpdateWrapper<MdInstanceAlias>()
                    .eq(MdInstanceAlias::getNewInstanceId, item.getId())
                    .set(MdInstanceAlias::getNewInstanceId, survivor.getId()));
            MdInstanceAlias alias = new MdInstanceAlias();
            alias.setId(idGenerator.nextId());
            alias.setOldInstanceId(item.getId());
            alias.setNewInstanceId(survivor.getId());
            alias.setMergedAt(now);
            alias.setMergedBy(operatorId);
            alias.setReason(reason);
            aliasMapper.insert(alias);
        }
        Map<String, Object> survivorBefore = snapshotMap(survivor, survivorBeforeAttrs,
                MdInstanceStatus.ACTIVE.name(), survivorBeforeVersion);
        Map<String, Object> survivorAfter = snapshotMap(survivor, survivorAttrs,
                MdInstanceStatus.ACTIVE.name(), survivorBeforeVersion + 1);
        survivorAfter.put("mergedIds", merged.stream().map(MdInstance::getId).toList());
        insertChangeLog(survivor, MdOperation.MERGE, survivorBefore, survivorAfter, operatorId,
                survivor.getOrgId(), reason, now);
        for (MdInstance item : merged) {
            Map<String, Object> before = snapshotMap(item, mergedBeforeAttrs.get(item.getId()),
                    MdInstanceStatus.ACTIVE.name(), mergedBeforeVersions.get(item.getId()));
            Map<String, Object> after = snapshotMap(item, mergedBeforeAttrs.get(item.getId()),
                    MdInstanceStatus.MERGED.name(), mergedBeforeVersions.get(item.getId()) + 1);
            after.put("mergedIntoId", survivor.getId());
            insertChangeLog(item, MdOperation.MERGE, before, after, operatorId, item.getOrgId(), reason, now);
        }
    }

    private boolean isMissing(Object value) {
        return value == null || (value instanceof String text && text.isBlank());
    }

    private void insertKeysSkipConflict(MdInstance instance, List<MdAttribute> definitions,
            Map<String, Object> attrs, Instant now) {
        for (MdAttribute def : definitions) {
            if (!"ENABLED".equals(def.getStatus()) || !Boolean.TRUE.equals(def.getUniqueFlag())) {
                continue;
            }
            Object value = attrs.get(def.getAttrCode());
            if (value == null || (value instanceof String text && text.isEmpty())) {
                continue;
            }
            MdInstanceKey key = new MdInstanceKey();
            key.setId(idGenerator.nextId());
            key.setTypeId(instance.getTypeId());
            key.setInstanceId(instance.getId());
            key.setAttrCode(def.getAttrCode());
            key.setValueNorm(MdmInstanceValidator.normalizeUniqueValue(
                    MdAttrDataType.valueOf(def.getDataType()), value));
            key.setCreatedAt(now);
            try {
                keyMapper.insert(key);
            } catch (DuplicateKeyException e) {
                continue;
            }
        }
    }

    private Long toLong(Object value) {
        if (value instanceof Number number) {
            return number.longValue();
        }
        if (value instanceof String text && !text.isBlank()) {
            try {
                return Long.parseLong(text.trim());
            } catch (NumberFormatException e) {
                return null;
            }
        }
        return null;
    }

    private List<Long> toLongList(Object value) {
        List<Long> result = new ArrayList<>();
        if (value instanceof Collection<?> collection) {
            for (Object item : collection) {
                Long id = toLong(item);
                if (id != null) {
                    result.add(id);
                }
            }
        }
        return result;
    }

    @Transactional(rollbackFor = Exception.class)
    @AuditLog(module = "mdm", action = AuditAction.CREATE, mode = AuditMode.ASYNC,
            objectType = "mdm_instance", objectIdAfter = "#result.id().toString()", captureAfter = true,
            summary = "新增主数据草稿")
    public MasterDataDTO create(MasterDataCreateCmd cmd) {
        if (cmd == null) {
            throw new BusinessException(ErrorCode.PARAM_INVALID, "命令不能为空");
        }
        MdType type = requireEnabledType(cmd.typeCode());
        TenantContext ctx = tenantCtxProvider.require();
        Long curOrgId = ctx.orgId();
        boolean rootOrSystem = rootOrSystem(curOrgId);
        MdVisibility visibility = cmd.visibility();
        Long orgId;
        MaintainScope scope = MaintainScope.valueOf(type.getMaintainScope());
        switch (scope) {
            case GLOBAL -> {
                if (!rootOrSystem) {
                    throw new BusinessException(MdmErrorCode.MDM_ORG_FORBIDDEN);
                }
                visibility = MdVisibility.GLOBAL;
                orgId = null;
            }
            case ORG, ORG_AND_SUB -> {
                if (curOrgId == null) {
                    throw new BusinessException(MdmErrorCode.MDM_ORG_REQUIRED);
                }
                if (visibility == MdVisibility.GLOBAL) {
                    if (!rootOrSystem) {
                        throw new BusinessException(MdmErrorCode.MDM_VISIBILITY_FORBIDDEN);
                    }
                    orgId = null;
                } else {
                    orgId = curOrgId;
                }
            }
            default -> throw new BusinessException(ErrorCode.PARAM_INVALID, "维护范围非法");
        }
        validateCategory(type, cmd.categoryId());
        List<MdAttribute> definitions = definitions(type.getId());
        Map<String, Object> attrs = MdmInstanceValidator.validate(definitions, cmd.attributes(),
                refChecker(curOrgId), true);
        String code = codeGenerator.allocate(type.getCode(), cmd.code(), LocalDate.now(MdmCodeGenerator.ZONE),
                candidate -> instanceMapper.selectCount(new LambdaQueryWrapper<MdInstance>()
                        .eq(MdInstance::getTypeId, type.getId()).eq(MdInstance::getCode, candidate)) > 0);
        String name = requireName(cmd.name());
        long instanceId = idGenerator.nextId();
        Instant now = Instant.now();
        MdInstance instance = new MdInstance();
        instance.setId(instanceId);
        instance.setTypeId(type.getId());
        instance.setTypeCode(type.getCode());
        instance.setCode(code);
        instance.setName(name);
        instance.setNameNorm(MdmInstanceValidator.normalizeName(name));
        instance.setCategoryId(cmd.categoryId());
        instance.setOrgId(orgId);
        instance.setVisibility(visibility.name());
        instance.setStatus(STATUS_DRAFT);
        instance.setAttrs(JsonUtils.toJson(attrs));
        instance.setVersion(0);
        instance.setDeleted(false);
        instance.setCreatedAt(now);
        instance.setCreatedBy(ctx.userId());
        instance.setUpdatedAt(now);
        instance.setUpdatedBy(ctx.userId());
        try {
            instanceMapper.insert(instance);
        } catch (DuplicateKeyException e) {
            throw new BusinessException(MdmErrorCode.MDM_CODE_DUPLICATE);
        }
        insertKeys(instance, definitions, attrs, now);
        writeChangeLog(instance, MdOperation.CREATE, null, attrs, ctx.userId(), orgId, cmd.reason(), now);
        return toDto(instance);
    }

    @Transactional(rollbackFor = Exception.class)
    @AuditLog(module = "mdm", action = AuditAction.UPDATE, mode = AuditMode.ASYNC,
            objectType = "mdm_instance", objectId = "#p0.instanceId().toString()", captureBefore = true,
            captureAfter = true, summary = "修改主数据草稿")
    public MasterDataUpdateResultDTO update(MasterDataUpdateCmd cmd) {
        if (cmd == null) {
            throw new BusinessException(ErrorCode.PARAM_INVALID, "命令不能为空");
        }
        MdInstance instance = instanceMapper.selectById(cmd.instanceId());
        if (instance == null) {
            throw new BusinessException(MdmErrorCode.MDM_INSTANCE_NOT_FOUND);
        }
        Long curOrgId = tenantCtxProvider.currentOrgId().orElse(null);
        if (!visible(instance, curOrgId)) {
            throw new BusinessException(MdmErrorCode.MDM_INSTANCE_NOT_FOUND);
        }
        MdType type = requireEnabledType(instance.getTypeCode());
        checkMaintain(type, instance.getOrgId(), curOrgId);
        boolean draft = STATUS_DRAFT.equals(instance.getStatus());
        boolean approvalUpdate = MdInstanceStatus.ACTIVE.name().equals(instance.getStatus())
                && Boolean.TRUE.equals(type.getApprovalRequired());
        if (!draft && !approvalUpdate) {
            throw new BusinessException(MdmErrorCode.MDM_INSTANCE_STATUS_INVALID);
        }
        if (!instance.getVersion().equals(cmd.version())) {
            throw new BusinessException(MdmErrorCode.MDM_VERSION_CONFLICT);
        }
        validateCategory(type, cmd.categoryId());
        List<MdAttribute> definitions = definitions(type.getId());
        Map<String, Object> oldAttrs = parseAttrs(instance.getAttrs());
        Map<String, Object> input = cmd.attributes() == null ? new LinkedHashMap<>()
                : new LinkedHashMap<>(cmd.attributes());
        for (MdAttribute def : definitions) {
            if (Boolean.TRUE.equals(def.getSensitive()) && oldAttrs.containsKey(def.getAttrCode())) {
                Object value = input.get(def.getAttrCode());
                if (value == null || (value instanceof String s && s.isEmpty())
                        || MdmInstanceValidator.MASK.equals(value)) {
                    input.put(def.getAttrCode(), oldAttrs.get(def.getAttrCode()));
                }
            }
        }
        Map<String, Object> attrs = MdmInstanceValidator.validate(definitions, input, refChecker(curOrgId), true);
        TenantContext ctx = tenantCtxProvider.require();
        String name = requireName(cmd.name());
        Instant now = Instant.now();
        if (approvalUpdate) {
            Map<String, Object> before = snapshotMap(instance, oldAttrs, instance.getStatus(),
                    instance.getVersion());
            Map<String, Object> after = new LinkedHashMap<>();
            after.put("code", instance.getCode());
            after.put("name", name);
            after.put("categoryId", cmd.categoryId());
            after.put("attrs", attrs);
            after.put("status", instance.getStatus());
            after.put("version", instance.getVersion());
            MdChange change = changeWriter.submit(instance, MdChangeType.UPDATE, before, after,
                    instance.getVersion(), cmd.reason(), ctx);
            return new MasterDataUpdateResultDTO(change.getId(), false, instance.getVersion());
        }
        instance.setName(name);
        instance.setNameNorm(MdmInstanceValidator.normalizeName(name));
        instance.setCategoryId(cmd.categoryId());
        instance.setAttrs(JsonUtils.toJson(attrs));
        instance.setUpdatedAt(now);
        instance.setUpdatedBy(ctx.userId());
        int beforeVersion = instance.getVersion();
        if (instanceMapper.updateById(instance) != 1) {
            throw new BusinessException(MdmErrorCode.MDM_VERSION_CONFLICT);
        }
        keyMapper.delete(new LambdaQueryWrapper<MdInstanceKey>().eq(MdInstanceKey::getInstanceId,
                instance.getId()));
        insertKeys(instance, definitions, attrs, now);
        writeChangeLog(instance, MdOperation.UPDATE, oldAttrs, attrs, instance.getStatus(), beforeVersion,
                ctx.userId(), instance.getOrgId(), cmd.reason(), now);
        return new MasterDataUpdateResultDTO(null, true, instance.getVersion());
    }

    @Transactional(rollbackFor = Exception.class)
    @AuditLog(module = "mdm", action = AuditAction.SUBMIT, mode = AuditMode.ASYNC,
            objectType = "mdm_instance", objectId = "#p0.toString()", captureBefore = false,
            captureAfter = true, summary = "提交主数据实例")
    public MasterDataDTO submit(Long instanceId, String comment) {
        MdInstance instance = requireVisible(instanceId);
        MdType type = requireEnabled(requireMaintainable(instance));
        MdmInstanceLifecycle.require(MdmInstanceLifecycle.Action.SUBMIT, instance.getStatus());
        TenantContext ctx = tenantCtxProvider.require();
        Instant now = Instant.now();
        if (Boolean.TRUE.equals(type.getApprovalRequired())) {
            instance.setStatus(MdInstanceStatus.PENDING.name());
            instance.setUpdatedAt(now);
            instance.setUpdatedBy(ctx.userId());
            if (instanceMapper.updateById(instance) != 1) {
                throw new BusinessException(MdmErrorCode.MDM_VERSION_CONFLICT);
            }
            Map<String, Object> snapshot = snapshotMap(instance, parseAttrs(instance.getAttrs()),
                    MdInstanceStatus.PENDING.name(), instance.getVersion());
            changeWriter.submit(instance, MdChangeType.CREATE, null, snapshot, instance.getVersion(),
                    comment, ctx);
            return toDto(instance);
        }
        instance.setStatus(MdInstanceStatus.ACTIVE.name());
        instance.setEffectiveAt(now);
        instance.setUpdatedAt(now);
        instance.setUpdatedBy(ctx.userId());
        int beforeVersion = instance.getVersion();
        if (instanceMapper.updateById(instance) != 1) {
            throw new BusinessException(MdmErrorCode.MDM_VERSION_CONFLICT);
        }
        writeChangeLog(instance, MdOperation.CREATE, null, parseAttrs(instance.getAttrs()),
                MdInstanceStatus.DRAFT.name(), beforeVersion, ctx.userId(), instance.getOrgId(), comment, now);
        return toDto(instance);
    }

    @Transactional(rollbackFor = Exception.class)
    @AuditLog(module = "mdm", action = AuditAction.UPDATE, mode = AuditMode.ASYNC,
            objectType = "mdm_instance", objectId = "#p0.toString()", captureBefore = true,
            captureAfter = true, summary = "停用主数据实例")
    public MasterDataDTO disable(Long instanceId, String reason) {
        MdInstance instance = requireVisible(instanceId);
        requireMaintainable(instance);
        MdmInstanceLifecycle.require(MdmInstanceLifecycle.Action.DISABLE, instance.getStatus());
        String beforeStatus = instance.getStatus();
        TenantContext ctx = tenantCtxProvider.require();
        Instant now = Instant.now();
        instance.setStatus(MdInstanceStatus.DISABLED.name());
        instance.setUpdatedAt(now);
        instance.setUpdatedBy(ctx.userId());
        int beforeVersion = instance.getVersion();
        if (instanceMapper.updateById(instance) != 1) {
            throw new BusinessException(MdmErrorCode.MDM_VERSION_CONFLICT);
        }
        Map<String, Object> attrs = parseAttrs(instance.getAttrs());
        writeChangeLog(instance, MdOperation.DISABLE, attrs, attrs, beforeStatus, beforeVersion,
                ctx.userId(), instance.getOrgId(), reason, now);
        return toDto(instance);
    }

    @Transactional(rollbackFor = Exception.class)
    @AuditLog(module = "mdm", action = AuditAction.UPDATE, mode = AuditMode.ASYNC,
            objectType = "mdm_instance", objectId = "#p0.toString()", captureBefore = true,
            captureAfter = true, summary = "启用主数据实例")
    public MasterDataDTO enable(Long instanceId) {
        MdInstance instance = requireVisible(instanceId);
        requireMaintainable(instance);
        MdmInstanceLifecycle.require(MdmInstanceLifecycle.Action.ENABLE, instance.getStatus());
        String beforeStatus = instance.getStatus();
        TenantContext ctx = tenantCtxProvider.require();
        Instant now = Instant.now();
        instance.setStatus(MdInstanceStatus.ACTIVE.name());
        instance.setUpdatedAt(now);
        instance.setUpdatedBy(ctx.userId());
        int beforeVersion = instance.getVersion();
        if (instanceMapper.updateById(instance) != 1) {
            throw new BusinessException(MdmErrorCode.MDM_VERSION_CONFLICT);
        }
        Map<String, Object> attrs = parseAttrs(instance.getAttrs());
        writeChangeLog(instance, MdOperation.ENABLE, attrs, attrs, beforeStatus, beforeVersion,
                ctx.userId(), instance.getOrgId(), null, now);
        return toDto(instance);
    }

    @Transactional(rollbackFor = Exception.class)
    @AuditLog(module = "mdm", action = AuditAction.ARCHIVE, mode = AuditMode.ASYNC,
            objectType = "mdm_instance", objectId = "#p0.toString()", captureBefore = true,
            captureAfter = true, summary = "归档主数据实例")
    public MasterDataDTO archive(Long instanceId, String reason) {
        MdInstance instance = requireVisible(instanceId);
        requireMaintainable(instance);
        MdmInstanceLifecycle.require(MdmInstanceLifecycle.Action.ARCHIVE, instance.getStatus());
        String beforeStatus = instance.getStatus();
        TenantContext ctx = tenantCtxProvider.require();
        Instant now = Instant.now();
        instance.setStatus(MdInstanceStatus.ARCHIVED.name());
        instance.setArchivedAt(now);
        instance.setUpdatedAt(now);
        instance.setUpdatedBy(ctx.userId());
        int beforeVersion = instance.getVersion();
        if (instanceMapper.updateById(instance) != 1) {
            throw new BusinessException(MdmErrorCode.MDM_VERSION_CONFLICT);
        }
        Map<String, Object> attrs = parseAttrs(instance.getAttrs());
        writeChangeLog(instance, MdOperation.ARCHIVE, attrs, attrs, beforeStatus, beforeVersion,
                ctx.userId(), instance.getOrgId(), reason, now);
        return toDto(instance);
    }

    @Transactional(rollbackFor = Exception.class)
    @AuditLog(module = "mdm", action = AuditAction.DELETE, mode = AuditMode.ASYNC,
            objectType = "mdm_instance", objectId = "#p0.toString()", captureBefore = true,
            summary = "删除主数据草稿")
    public void delete(Long instanceId) {
        MdInstance instance = requireVisible(instanceId);
        requireMaintainable(instance);
        MdmInstanceLifecycle.require(MdmInstanceLifecycle.Action.DELETE, instance.getStatus());
        keyMapper.delete(new LambdaQueryWrapper<MdInstanceKey>().eq(MdInstanceKey::getInstanceId, instanceId));
        instanceMapper.deleteById(instanceId);
    }

    public void applyCreateChange(MdChange change, long operatorId, Instant now) {
        MdInstance instance = instanceMapper.selectById(change.getInstanceId());
        if (instance == null || !MdInstanceStatus.PENDING.name().equals(instance.getStatus())
                || !change.getVersion().equals(instance.getVersion())) {
            throw new BusinessException(MdmErrorCode.MDM_CHANGE_APPLY_FAILED);
        }
        requireEnabledType(instance.getTypeCode());
        instance.setStatus(MdInstanceStatus.ACTIVE.name());
        instance.setEffectiveAt(now);
        instance.setUpdatedAt(now);
        instance.setUpdatedBy(operatorId);
        if (instanceMapper.updateById(instance) != 1) {
            throw new BusinessException(MdmErrorCode.MDM_CHANGE_APPLY_FAILED);
        }
        writeChangeLog(instance, MdOperation.CREATE, null, parseAttrs(instance.getAttrs()),
                MdInstanceStatus.DRAFT.name(), change.getVersion(), operatorId, instance.getOrgId(),
                change.getReason(), now);
    }

    public void applyUpdateChange(MdChange change, long operatorId, Instant now) {
        MdInstance instance = instanceMapper.selectById(change.getInstanceId());
        if (instance == null || !MdInstanceStatus.ACTIVE.name().equals(instance.getStatus())
                || !change.getVersion().equals(instance.getVersion())) {
            throw new BusinessException(MdmErrorCode.MDM_CHANGE_APPLY_FAILED);
        }
        requireEnabledType(instance.getTypeCode());
        Map<String, Object> after = JsonUtils.toMap(change.getAfterJson());
        Map<String, Object> beforeSnapshot = change.getBeforeJson() == null ? null
                : JsonUtils.toMap(change.getBeforeJson());
        Map<String, Object> beforeAttrs = beforeSnapshot == null
                ? parseAttrs(instance.getAttrs()) : attrMap(beforeSnapshot.get("attrs"));
        Map<String, Object> afterAttrs = attrMap(after.get("attrs"));
        List<MdAttribute> definitions = definitions(instance.getTypeId());
        ensureUniqueFree(instance.getTypeId(), instance.getId(), definitions, afterAttrs);
        String name = requireName(after.get("name") == null ? null : String.valueOf(after.get("name")));
        Object rawCategory = after.get("categoryId");
        Long categoryId = rawCategory == null ? null : ((Number) rawCategory).longValue();
        Map<String, Object> before = snapshotMap(instance, beforeAttrs, instance.getStatus(),
                instance.getVersion());
        instance.setName(name);
        instance.setNameNorm(MdmInstanceValidator.normalizeName(name));
        instance.setCategoryId(categoryId);
        instance.setAttrs(JsonUtils.toJson(afterAttrs));
        instance.setUpdatedAt(now);
        instance.setUpdatedBy(operatorId);
        if (instanceMapper.updateById(instance) != 1) {
            throw new BusinessException(MdmErrorCode.MDM_CHANGE_APPLY_FAILED);
        }
        keyMapper.delete(new LambdaQueryWrapper<MdInstanceKey>().eq(MdInstanceKey::getInstanceId,
                instance.getId()));
        insertKeys(instance, definitions, afterAttrs, now);
        insertChangeLog(instance, MdOperation.UPDATE, before,
                snapshotMap(instance, afterAttrs, instance.getStatus(), instance.getVersion()),
                operatorId, instance.getOrgId(), change.getReason(), now);
    }

    public void revertCreateChange(MdChange change, long operatorId) {
        MdInstance instance = instanceMapper.selectById(change.getInstanceId());
        if (instance == null || !MdInstanceStatus.PENDING.name().equals(instance.getStatus())) {
            return;
        }
        instance.setStatus(MdInstanceStatus.DRAFT.name());
        instance.setUpdatedAt(Instant.now());
        instance.setUpdatedBy(operatorId);
        instanceMapper.updateById(instance);
    }

    private void ensureUniqueFree(long typeId, long instanceId, List<MdAttribute> definitions,
            Map<String, Object> attrs) {
        for (MdAttribute def : definitions) {
            if (!"ENABLED".equals(def.getStatus()) || !Boolean.TRUE.equals(def.getUniqueFlag())) {
                continue;
            }
            Object value = attrs.get(def.getAttrCode());
            if (value == null || (value instanceof String s && s.isEmpty())) {
                continue;
            }
            String normalized = MdmInstanceValidator.normalizeUniqueValue(
                    MdAttrDataType.valueOf(def.getDataType()), value);
            long count = keyMapper.selectCount(new LambdaQueryWrapper<MdInstanceKey>()
                    .eq(MdInstanceKey::getTypeId, typeId)
                    .eq(MdInstanceKey::getAttrCode, def.getAttrCode())
                    .eq(MdInstanceKey::getValueNorm, normalized)
                    .ne(MdInstanceKey::getInstanceId, instanceId));
            if (count > 0) {
                throw new BusinessException(MdmErrorCode.MDM_CHANGE_APPLY_FAILED);
            }
        }
    }

    private Map<String, Object> attrMap(Object value) {
        Map<String, Object> result = new LinkedHashMap<>();
        if (value instanceof Map<?, ?> map) {
            for (Map.Entry<?, ?> entry : map.entrySet()) {
                result.put(String.valueOf(entry.getKey()), entry.getValue());
            }
        }
        return result;
    }

    private MdInstance requireVisible(Long instanceId) {
        if (instanceId == null) {
            throw new BusinessException(MdmErrorCode.MDM_INSTANCE_NOT_FOUND);
        }
        MdInstance instance = instanceMapper.selectById(instanceId);
        if (instance == null || !visible(instance, tenantCtxProvider.currentOrgId().orElse(null))) {
            throw new BusinessException(MdmErrorCode.MDM_INSTANCE_NOT_FOUND);
        }
        return instance;
    }

    private MdType requireMaintainable(MdInstance instance) {
        MdType type = requireType(instance.getTypeCode());
        checkMaintain(type, instance.getOrgId(), tenantCtxProvider.currentOrgId().orElse(null));
        return type;
    }

    private void applyAttrFilters(LambdaQueryWrapper<MdInstance> wrapper, MdType type,
            Map<String, String> attrFilters) {
        if (attrFilters == null || attrFilters.isEmpty()) {
            return;
        }
        Map<String, MdAttribute> enabled = new LinkedHashMap<>();
        if (type != null) {
            for (MdAttribute def : definitions(type.getId())) {
                if ("ENABLED".equals(def.getStatus())) {
                    enabled.put(def.getAttrCode(), def);
                }
            }
        }
        MdmQueryRules.validateAttrFilters(attrFilters, type == null ? null : enabled);
        for (Map.Entry<String, String> entry : attrFilters.entrySet()) {
            MdAttribute def = enabled.get(entry.getKey());
            MdAttrDataType dataType = MdAttrDataType.valueOf(def.getDataType());
            String normalized = MdmInstanceValidator.normalizeUniqueValue(dataType, entry.getValue());
            if (Boolean.TRUE.equals(def.getUniqueFlag())) {
                wrapper.apply("EXISTS (SELECT 1 FROM eaio_mdm.md_instance_key k "
                        + "WHERE k.instance_id = eaio_mdm.md_instance.id AND k.attr_code = {0} "
                        + "AND k.value_norm = {1})", def.getAttrCode(), normalized);
            } else {
                wrapper.apply("lower(regexp_replace(btrim(normalize(attrs ->> {0}, NFKC)), '\\s+', ' ', 'g')) = {1}",
                        def.getAttrCode(), normalized);
            }
        }
    }

    private void applyVisibility(LambdaQueryWrapper<MdInstance> wrapper, Long orgId) {
        if (orgId == null) {
            return;
        }
        List<Long> subtreeIds = subtreeIds(orgId);
        wrapper.and(w -> {
            w.eq(MdInstance::getVisibility, MdVisibility.GLOBAL.name());
            if (subtreeIds != null && !subtreeIds.isEmpty()) {
                w.or(o -> o.eq(MdInstance::getVisibility, MdVisibility.ORG.name())
                        .in(MdInstance::getOrgId, subtreeIds));
            }
        });
    }

    private void applySort(LambdaQueryWrapper<MdInstance> wrapper, String sortBy, String sortOrder) {
        String column = MdmQueryRules.sortBy(sortBy);
        boolean asc = MdmQueryRules.ascending(sortOrder);
        switch (column) {
            case "created_at" -> wrapper.orderBy(true, asc, MdInstance::getCreatedAt);
            case "updated_at" -> wrapper.orderBy(true, asc, MdInstance::getUpdatedAt);
            case "code" -> wrapper.orderBy(true, asc, MdInstance::getCode);
            case "name" -> wrapper.orderBy(true, asc, MdInstance::getName);
            default -> throw new BusinessException(ErrorCode.PARAM_INVALID, "sortBy 不在白名单内");
        }
        wrapper.orderByDesc(MdInstance::getId);
    }

    private void checkMaintain(MdType type, Long instanceOrgId, Long curOrgId) {
        MaintainScope scope = MaintainScope.valueOf(type.getMaintainScope());
        boolean rootOrSystem = rootOrSystem(curOrgId);
        switch (scope) {
            case GLOBAL -> {
                if (!rootOrSystem) {
                    throw new BusinessException(MdmErrorCode.MDM_ORG_FORBIDDEN);
                }
            }
            case ORG -> {
                if (curOrgId == null) {
                    throw new BusinessException(MdmErrorCode.MDM_ORG_REQUIRED);
                }
                if (instanceOrgId == null || !curOrgId.equals(instanceOrgId)) {
                    throw new BusinessException(MdmErrorCode.MDM_ORG_FORBIDDEN);
                }
            }
            case ORG_AND_SUB -> {
                if (curOrgId == null) {
                    throw new BusinessException(MdmErrorCode.MDM_ORG_REQUIRED);
                }
                if (instanceOrgId == null || (!curOrgId.equals(instanceOrgId)
                        && !subtreeIds(curOrgId).contains(instanceOrgId))) {
                    throw new BusinessException(MdmErrorCode.MDM_ORG_FORBIDDEN);
                }
            }
            default -> throw new BusinessException(ErrorCode.PARAM_INVALID, "维护范围非法");
        }
    }

    private MdmInstanceValidator.RefChecker refChecker(Long curOrgId) {
        return (refTypeCode, targetId) -> {
            MdInstance target = instanceMapper.selectById(targetId);
            return target != null && "ACTIVE".equals(target.getStatus())
                    && refTypeCode.equals(target.getTypeCode()) && visible(target, curOrgId);
        };
    }

    private boolean visible(MdInstance instance, Long curOrgId) {
        if (curOrgId == null) {
            return true;
        }
        if (MdVisibility.GLOBAL.name().equals(instance.getVisibility())) {
            return true;
        }
        if (instance.getOrgId() == null) {
            return false;
        }
        List<Long> subtreeIds = subtreeIds(curOrgId);
        return subtreeIds != null && subtreeIds.contains(instance.getOrgId());
    }

    private List<Long> subtreeIds(Long orgId) {
        try {
            List<Long> ids = orgApi.subtreeIds(orgId);
            return ids == null ? List.of() : ids;
        } catch (RuntimeException e) {
            throw new BusinessException(MdmErrorCode.MDM_IAM_UNAVAILABLE);
        }
    }

    private boolean rootOrSystem(Long curOrgId) {
        if (curOrgId == null) {
            return true;
        }
        try {
            return orgApi.get(curOrgId).map(node -> node.parentId() == null).orElse(false);
        } catch (RuntimeException e) {
            throw new BusinessException(MdmErrorCode.MDM_IAM_UNAVAILABLE);
        }
    }

    private void validateCategory(MdType type, Long categoryId) {
        if (categoryId == null) {
            return;
        }
        MdCategory category = categoryMapper.selectById(categoryId);
        if (category == null) {
            throw new BusinessException(MdmErrorCode.MDM_CATEGORY_NOT_FOUND);
        }
        if (!type.getId().equals(category.getTypeId())) {
            throw new BusinessException(MdmErrorCode.MDM_CATEGORY_TYPE_MISMATCH);
        }
    }

    private void insertKeys(MdInstance instance, List<MdAttribute> definitions, Map<String, Object> attrs,
            Instant now) {
        for (MdAttribute def : definitions) {
            if (!"ENABLED".equals(def.getStatus()) || !Boolean.TRUE.equals(def.getUniqueFlag())) {
                continue;
            }
            Object value = attrs.get(def.getAttrCode());
            if (value == null || (value instanceof String s && s.isEmpty())) {
                continue;
            }
            MdInstanceKey key = new MdInstanceKey();
            key.setId(idGenerator.nextId());
            key.setTypeId(instance.getTypeId());
            key.setInstanceId(instance.getId());
            key.setAttrCode(def.getAttrCode());
            key.setValueNorm(MdmInstanceValidator.normalizeUniqueValue(
                    MdAttrDataType.valueOf(def.getDataType()), value));
            key.setCreatedAt(now);
            try {
                keyMapper.insert(key);
            } catch (DuplicateKeyException e) {
                throw new BusinessException(MdmErrorCode.MDM_ATTRIBUTE_UNIQUE_DUPLICATE);
            }
        }
    }

    private void writeChangeLog(MdInstance instance, MdOperation operation, Map<String, Object> before,
            Map<String, Object> afterAttrs, long operatorId, Long orgId, String reason, Instant now) {
        writeChangeLog(instance, operation, before, afterAttrs, instance.getStatus(), null, operatorId, orgId,
                reason, now);
    }

    private void writeChangeLog(MdInstance instance, MdOperation operation, Map<String, Object> before,
            Map<String, Object> afterAttrs, String beforeStatus, Integer beforeVersion, long operatorId,
            Long orgId, String reason, Instant now) {
        insertChangeLog(instance, operation,
                before == null ? null : snapshotMap(instance, before, beforeStatus,
                        beforeVersion == null ? instance.getVersion() : beforeVersion),
                snapshotMap(instance, afterAttrs, instance.getStatus(), instance.getVersion()),
                operatorId, orgId, reason, now);
    }

    private void insertChangeLog(MdInstance instance, MdOperation operation, Map<String, Object> beforeSnapshot,
            Map<String, Object> afterSnapshot, long operatorId, Long orgId, String reason, Instant now) {
        MdChangeLog log = new MdChangeLog();
        log.setId(idGenerator.nextId());
        log.setTypeId(instance.getTypeId());
        log.setTypeCode(instance.getTypeCode());
        log.setInstanceId(instance.getId());
        log.setChangeType(operation.name());
        log.setBeforeJson(beforeSnapshot == null ? null : JsonUtils.toJson(beforeSnapshot));
        log.setAfterJson(JsonUtils.toJson(afterSnapshot));
        log.setOperatorId(operatorId);
        log.setOrgId(orgId);
        log.setReason(reason);
        log.setTraceId(MDC.get("traceId"));
        log.setCreatedAt(now);
        changeLogMapper.insert(log);
        eventPublisher.publishInstanceChange(log, instance, operation, afterSnapshot, operatorId, orgId, now);
    }

    private Map<String, Object> snapshotMap(MdInstance instance, Map<String, Object> attrs, String status,
            Integer version) {
        Map<String, Object> map = new LinkedHashMap<>();
        map.put("code", instance.getCode());
        map.put("name", instance.getName());
        map.put("categoryId", instance.getCategoryId());
        map.put("attrs", attrs);
        map.put("status", status);
        map.put("version", version);
        return map;
    }

    private List<MdAttribute> definitions(long typeId) {
        return attributeMapper.selectList(new LambdaQueryWrapper<MdAttribute>()
                .eq(MdAttribute::getTypeId, typeId)
                .orderByAsc(MdAttribute::getSortOrder).orderByAsc(MdAttribute::getId));
    }

    private List<MdAttribute> definitions(String typeCode) {
        MdType type = requireType(typeCode);
        return definitions(type.getId());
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

    private MdType requireEnabledType(String typeCode) {
        return requireEnabled(requireType(typeCode));
    }

    private MdType requireEnabled(MdType type) {
        if (!"ENABLED".equals(type.getStatus())) {
            throw new BusinessException(MdmErrorCode.MDM_TYPE_DISABLED);
        }
        return type;
    }

    private MasterDataDTO toDto(MdInstance instance) {
        return new MasterDataDTO(instance.getId(), instance.getTypeCode(), instance.getCode(), instance.getName(),
                instance.getCategoryId(), instance.getOrgId(), MdVisibility.valueOf(instance.getVisibility()),
                MdInstanceStatus.valueOf(instance.getStatus()), parseAttrs(instance.getAttrs()), instance.getVersion(),
                instance.getEffectiveAt(), instance.getUpdatedAt(), mergedIntoIdOf(instance));
    }

    private Map<String, Object> parseAttrs(String json) {
        if (json == null || json.isBlank()) {
            return new LinkedHashMap<>();
        }
        return new LinkedHashMap<>(JsonUtils.toMap(json));
    }

    private Map<String, Object> parseSnapshot(String json, List<MdAttribute> definitions) {
        if (json == null || json.isBlank()) {
            return null;
        }
        Map<String, Object> snapshot = new LinkedHashMap<>(JsonUtils.toMap(json));
        Object attrs = snapshot.get("attrs");
        if (attrs instanceof Map<?, ?> attrMap) {
            Map<String, Object> converted = new LinkedHashMap<>();
            for (Map.Entry<?, ?> entry : attrMap.entrySet()) {
                converted.put(String.valueOf(entry.getKey()), entry.getValue());
            }
            snapshot.put("attrs", MdmInstanceValidator.mask(converted, definitions));
        }
        return snapshot;
    }

    private String requireName(String name) {
        String value = name == null ? null : name.trim();
        if (value == null || value.isEmpty() || value.length() > 256) {
            throw new BusinessException(ErrorCode.PARAM_INVALID, "名称不能为空且不超过 256 字符");
        }
        return value;
    }

}
