package com.eaio.mdm.application.instance;

import java.time.Instant;
import java.time.LocalDate;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

import com.baomidou.mybatisplus.core.conditions.query.LambdaQueryWrapper;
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
import com.eaio.mdm.api.MdInstanceStatus;
import com.eaio.mdm.api.MdOperation;
import com.eaio.mdm.api.MdVisibility;
import com.eaio.mdm.api.MdmErrorCode;
import com.eaio.mdm.api.dto.MasterDataCreateCmd;
import com.eaio.mdm.api.dto.MasterDataDTO;
import com.eaio.mdm.api.dto.MasterDataHistoryDTO;
import com.eaio.mdm.api.dto.MasterDataQuery;
import com.eaio.mdm.api.dto.MasterDataUpdateCmd;
import com.eaio.mdm.api.dto.MasterDataUpdateResultDTO;
import com.eaio.mdm.application.config.MdmCodeGenerator;
import com.eaio.mdm.domain.config.MdAttribute;
import com.eaio.mdm.domain.config.MdCategory;
import com.eaio.mdm.domain.config.MdType;
import com.eaio.mdm.domain.instance.MdChangeLog;
import com.eaio.mdm.domain.instance.MdInstance;
import com.eaio.mdm.domain.instance.MdInstanceKey;
import com.eaio.mdm.infrastructure.persistence.mapper.MdAttributeMapper;
import com.eaio.mdm.infrastructure.persistence.mapper.MdCategoryMapper;
import com.eaio.mdm.infrastructure.persistence.mapper.MdChangeLogMapper;
import com.eaio.mdm.infrastructure.persistence.mapper.MdInstanceKeyMapper;
import com.eaio.mdm.infrastructure.persistence.mapper.MdInstanceMapper;
import com.eaio.mdm.infrastructure.persistence.mapper.MdTypeMapper;
import org.springframework.boot.autoconfigure.condition.ConditionalOnProperty;
import org.springframework.dao.DuplicateKeyException;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

@Service
@ConditionalOnProperty(name = "spring.datasource.url")
public class MdmInstanceService {

    private static final String STATUS_DRAFT = MdInstanceStatus.DRAFT.name();

    private final MdTypeMapper typeMapper;
    private final MdAttributeMapper attributeMapper;
    private final MdCategoryMapper categoryMapper;
    private final MdInstanceMapper instanceMapper;
    private final MdInstanceKeyMapper keyMapper;
    private final MdChangeLogMapper changeLogMapper;
    private final MdmCodeGenerator codeGenerator;
    private final IdGenerator idGenerator;
    private final TenantCtxProvider tenantCtxProvider;
    private final OrgApi orgApi;

    public MdmInstanceService(MdTypeMapper typeMapper, MdAttributeMapper attributeMapper,
            MdCategoryMapper categoryMapper, MdInstanceMapper instanceMapper, MdInstanceKeyMapper keyMapper,
            MdChangeLogMapper changeLogMapper, MdmCodeGenerator codeGenerator, IdGenerator idGenerator,
            TenantCtxProvider tenantCtxProvider, OrgApi orgApi) {
        this.typeMapper = typeMapper;
        this.attributeMapper = attributeMapper;
        this.categoryMapper = categoryMapper;
        this.instanceMapper = instanceMapper;
        this.keyMapper = keyMapper;
        this.changeLogMapper = changeLogMapper;
        this.codeGenerator = codeGenerator;
        this.idGenerator = idGenerator;
        this.tenantCtxProvider = tenantCtxProvider;
        this.orgApi = orgApi;
    }

    @Transactional(readOnly = true)
    public PageResult<MasterDataDTO> getPage(MasterDataQuery query) {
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
        applyVisibility(wrapper, tenantCtxProvider.currentOrgId().orElse(null));
        applySort(wrapper, query == null ? null : query.sortBy(), query == null ? null : query.sortOrder());
        Page<MdInstance> page = instanceMapper.selectPage(new Page<>(pageNum, pageSize), wrapper);
        return PageResult.from(pageNum, pageSize, page.getTotal(),
                page.getRecords().stream().map(this::toDto).toList());
    }

    @Transactional(readOnly = true)
    public MasterDataDTO get(long id) {
        MdInstance instance = instanceMapper.selectById(id);
        if (instance == null || !visible(instance, tenantCtxProvider.currentOrgId().orElse(null))) {
            throw new BusinessException(MdmErrorCode.MDM_INSTANCE_NOT_FOUND);
        }
        return toDto(instance);
    }

    @Transactional(readOnly = true)
    public List<MasterDataHistoryDTO> history(long instanceId) {
        MdInstance instance = instanceMapper.selectById(instanceId);
        if (instance == null || !visible(instance, tenantCtxProvider.currentOrgId().orElse(null))) {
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

    @Transactional(rollbackFor = Exception.class)
    @AuditLog(module = "mdm", action = AuditAction.CREATE, mode = AuditMode.ASYNC,
            objectType = "mdm_instance", objectIdAfter = "#result.id().toString()", captureAfter = true,
            summary = "新增主数据草稿")
    public MasterDataDTO create(MasterDataCreateCmd cmd) {
        if (cmd == null) {
            throw new BusinessException(ErrorCode.PARAM_INVALID, "命令不能为空");
        }
        MdType type = requireType(cmd.typeCode());
        if (!"ENABLED".equals(type.getStatus())) {
            throw new BusinessException(MdmErrorCode.MDM_TYPE_DISABLED);
        }
        TenantContext ctx = tenantCtxProvider.require();
        Long curOrgId = ctx.orgId();
        boolean rootOrSystem = curOrgId == null
                || orgApi.get(curOrgId).map(node -> node.parentId() == null).orElse(false);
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
        MdType type = requireType(instance.getTypeCode());
        checkMaintain(type, instance.getOrgId(), curOrgId);
        if (!STATUS_DRAFT.equals(instance.getStatus())) {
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
            objectType = "mdm_instance", objectId = "#p0.toString()", captureBefore = true,
            captureAfter = true, summary = "提交主数据实例")
    public MasterDataDTO submit(long instanceId, String comment) {
        MdInstance instance = requireVisible(instanceId);
        MdType type = requireMaintainable(instance);
        MdmInstanceLifecycle.require(MdmInstanceLifecycle.Action.SUBMIT, instance.getStatus());
        if (Boolean.TRUE.equals(type.getApprovalRequired())) {
            throw new BusinessException(MdmErrorCode.MDM_APPROVAL_UNAVAILABLE);
        }
        TenantContext ctx = tenantCtxProvider.require();
        Instant now = Instant.now();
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
    public MasterDataDTO disable(long instanceId, String reason) {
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
    public MasterDataDTO enable(long instanceId) {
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
    public MasterDataDTO archive(long instanceId, String reason) {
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
    public void delete(long instanceId) {
        MdInstance instance = requireVisible(instanceId);
        requireMaintainable(instance);
        MdmInstanceLifecycle.require(MdmInstanceLifecycle.Action.DELETE, instance.getStatus());
        keyMapper.delete(new LambdaQueryWrapper<MdInstanceKey>().eq(MdInstanceKey::getInstanceId, instanceId));
        instanceMapper.deleteById(instanceId);
    }

    private MdInstance requireVisible(long instanceId) {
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
                wrapper.apply("attrs ->> {0} = {1}", def.getAttrCode(), normalized);
            }
        }
    }

    private void applyVisibility(LambdaQueryWrapper<MdInstance> wrapper, Long orgId) {
        if (orgId == null) {
            return;
        }
        List<Long> subtreeIds = orgApi.subtreeIds(orgId);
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
        boolean rootOrSystem = curOrgId == null
                || orgApi.get(curOrgId).map(node -> node.parentId() == null).orElse(false);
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
                        && !orgApi.subtreeIds(curOrgId).contains(instanceOrgId))) {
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
        List<Long> subtreeIds = orgApi.subtreeIds(curOrgId);
        return subtreeIds != null && subtreeIds.contains(instance.getOrgId());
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
        MdChangeLog log = new MdChangeLog();
        log.setId(idGenerator.nextId());
        log.setTypeId(instance.getTypeId());
        log.setTypeCode(instance.getTypeCode());
        log.setInstanceId(instance.getId());
        log.setChangeType(operation.name());
        log.setBeforeJson(before == null ? null
                : JsonUtils.toJson(snapshotMap(instance, before, beforeStatus,
                        beforeVersion == null ? instance.getVersion() : beforeVersion)));
        log.setAfterJson(JsonUtils.toJson(snapshotMap(instance, afterAttrs, instance.getStatus(),
                instance.getVersion())));
        log.setOperatorId(operatorId);
        log.setOrgId(orgId);
        log.setReason(reason);
        log.setCreatedAt(now);
        changeLogMapper.insert(log);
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

    private MasterDataDTO toDto(MdInstance instance) {
        return new MasterDataDTO(instance.getId(), instance.getTypeCode(), instance.getCode(), instance.getName(),
                instance.getCategoryId(), instance.getOrgId(), MdVisibility.valueOf(instance.getVisibility()),
                MdInstanceStatus.valueOf(instance.getStatus()), parseAttrs(instance.getAttrs()), instance.getVersion(),
                instance.getEffectiveAt(), instance.getUpdatedAt(), null);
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
