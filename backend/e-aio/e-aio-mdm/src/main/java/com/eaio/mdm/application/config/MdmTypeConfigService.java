package com.eaio.mdm.application.config;

import java.time.Instant;
import java.util.ArrayList;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Map;
import java.util.Objects;
import java.util.Optional;
import java.util.Set;
import java.util.regex.Pattern;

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
import com.eaio.iam.api.TenantCtxProvider;
import com.eaio.iam.api.dto.TenantContext;
import com.eaio.mdm.api.MaintainScope;
import com.eaio.mdm.api.MdAttrDataType;
import com.eaio.mdm.api.MdCodeRuleStatus;
import com.eaio.mdm.api.MdTypeApi;
import com.eaio.mdm.api.MdTypeChangeType;
import com.eaio.mdm.api.MdmErrorCode;
import com.eaio.mdm.api.dto.MdAttributeDTO;
import com.eaio.mdm.api.dto.MdAttributeQuery;
import com.eaio.mdm.api.dto.MdAttributeSaveCmd;
import com.eaio.mdm.api.dto.MdCategoryDTO;
import com.eaio.mdm.api.dto.MdCategorySaveCmd;
import com.eaio.mdm.api.dto.MdCategoryTreeDTO;
import com.eaio.mdm.api.dto.MdCodeRuleDTO;
import com.eaio.mdm.api.dto.MdCodeRuleSaveCmd;
import com.eaio.mdm.api.dto.MdTypeDTO;
import com.eaio.mdm.api.dto.MdTypeQuery;
import com.eaio.mdm.api.dto.MdTypeSaveCmd;
import com.eaio.mdm.domain.config.MdAttribute;
import com.eaio.mdm.domain.config.MdCategory;
import com.eaio.mdm.domain.config.MdCodeRule;
import com.eaio.mdm.domain.config.MdType;
import com.eaio.mdm.application.event.MdmEventPublisher;
import com.eaio.mdm.infrastructure.persistence.mapper.MdAttributeMapper;
import com.eaio.mdm.infrastructure.persistence.mapper.MdCategoryMapper;
import com.eaio.mdm.infrastructure.persistence.mapper.MdCodeRuleMapper;
import com.eaio.mdm.infrastructure.persistence.mapper.MdTypeMapper;
import org.springframework.boot.autoconfigure.condition.ConditionalOnProperty;
import org.springframework.dao.DuplicateKeyException;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

@Service
@ConditionalOnProperty(name = "spring.datasource.url")
public class MdmTypeConfigService implements MdTypeApi {

    private static final Pattern TYPE_CODE = Pattern.compile("^[a-z][a-z0-9_]{1,31}$");
    private static final Pattern ATTR_CODE = Pattern.compile("^[a-z][a-z0-9_]{1,47}$");
    private static final int MAX_DEDUP_KEYS = 5;
    private static final int MAX_CATEGORY_DEPTH = 8;
    private static final String STATUS_ENABLED = "ENABLED";
    private static final String STATUS_DISABLED = "DISABLED";

    private final MdTypeMapper typeMapper;
    private final MdAttributeMapper attributeMapper;
    private final MdCategoryMapper categoryMapper;
    private final MdCodeRuleMapper codeRuleMapper;
    private final IdGenerator idGenerator;
    private final TenantCtxProvider tenantCtxProvider;
    private final MdmUsageCheck usageCheck;
    private final MdmEventPublisher eventPublisher;

    public MdmTypeConfigService(MdTypeMapper typeMapper, MdAttributeMapper attributeMapper,
            MdCategoryMapper categoryMapper, MdCodeRuleMapper codeRuleMapper, IdGenerator idGenerator,
            TenantCtxProvider tenantCtxProvider, MdmUsageCheck usageCheck, MdmEventPublisher eventPublisher) {
        this.typeMapper = typeMapper;
        this.attributeMapper = attributeMapper;
        this.categoryMapper = categoryMapper;
        this.codeRuleMapper = codeRuleMapper;
        this.idGenerator = idGenerator;
        this.tenantCtxProvider = tenantCtxProvider;
        this.usageCheck = usageCheck;
        this.eventPublisher = eventPublisher;
    }

    @Override
    @Transactional(readOnly = true)
    public Optional<MdTypeDTO> getType(String typeCode) {
        String code = trimToNull(typeCode);
        if (code == null) {
            return Optional.empty();
        }
        MdType type = findByCode(code);
        return Optional.ofNullable(type).map(this::toTypeDto);
    }

    @Override
    @Transactional(readOnly = true)
    public List<MdTypeDTO> listTypes(boolean includeDisabled) {
        LambdaQueryWrapper<MdType> wrapper = new LambdaQueryWrapper<>();
        if (!includeDisabled) {
            wrapper.eq(MdType::getStatus, STATUS_ENABLED);
        }
        wrapper.orderByAsc(MdType::getCode);
        return typeMapper.selectList(wrapper).stream().map(this::toTypeDto).toList();
    }

    @Transactional(readOnly = true)
    public PageResult<MdTypeDTO> typePage(MdTypeQuery query) {
        int pageNum = query == null || query.pageNum() <= 0 ? 1 : query.pageNum();
        int pageSize = query == null || query.pageSize() <= 0 ? 10 : Math.min(query.pageSize(), 200);
        LambdaQueryWrapper<MdType> wrapper = new LambdaQueryWrapper<>();
        if (query != null) {
            if (query.keyword() != null && !query.keyword().isBlank()) {
                String keyword = query.keyword().trim();
                wrapper.and(w -> w.like(MdType::getCode, keyword).or().like(MdType::getName, keyword));
            }
            if (query.status() != null && !query.status().isBlank()) {
                wrapper.eq(MdType::getStatus, query.status().trim());
            }
        }
        wrapper.orderByAsc(MdType::getCode).orderByAsc(MdType::getId);
        Page<MdType> page = typeMapper.selectPage(new Page<>(pageNum, pageSize), wrapper);
        List<MdTypeDTO> records = page.getRecords().stream().map(this::toTypeDto).toList();
        return PageResult.from(pageNum, pageSize, page.getTotal(), records);
    }

    @Override
    @Transactional(readOnly = true)
    public List<MdAttributeDTO> listAttributes(String typeCode) {
        MdType type = requireType(typeCode);
        LambdaQueryWrapper<MdAttribute> wrapper = new LambdaQueryWrapper<>();
        wrapper.eq(MdAttribute::getTypeId, type.getId())
                .orderByAsc(MdAttribute::getSortOrder)
                .orderByAsc(MdAttribute::getId);
        return attributeMapper.selectList(wrapper).stream().map(this::toAttributeDto).toList();
    }

    @Transactional(readOnly = true)
    public PageResult<MdAttributeDTO> attributePage(MdAttributeQuery query) {
        if (query == null || query.typeCode() == null || query.typeCode().isBlank()) {
            throw new BusinessException(ErrorCode.PARAM_INVALID, "typeCode 不能为空");
        }
        MdType type = requireType(query.typeCode());
        int pageNum = query.pageNum() <= 0 ? 1 : query.pageNum();
        int pageSize = query.pageSize() <= 0 ? 10 : Math.min(query.pageSize(), 200);
        LambdaQueryWrapper<MdAttribute> wrapper = new LambdaQueryWrapper<>();
        wrapper.eq(MdAttribute::getTypeId, type.getId())
                .orderByAsc(MdAttribute::getSortOrder)
                .orderByAsc(MdAttribute::getId);
        Page<MdAttribute> page = attributeMapper.selectPage(new Page<>(pageNum, pageSize), wrapper);
        List<MdAttributeDTO> records = page.getRecords().stream().map(this::toAttributeDto).toList();
        return PageResult.from(pageNum, pageSize, page.getTotal(), records);
    }

    @Transactional(readOnly = true)
    public MdAttributeDTO getAttribute(String typeCode, String attrCode) {
        MdType type = requireType(typeCode);
        MdAttribute attr = findAttribute(type.getId(), attrCode);
        if (attr == null) {
            throw new BusinessException(MdmErrorCode.MDM_ATTRIBUTE_NOT_FOUND);
        }
        return toAttributeDto(attr);
    }

    @Transactional(readOnly = true)
    public MdCategoryDTO getCategory(long categoryId) {
        MdCategory category = categoryMapper.selectById(categoryId);
        if (category == null) {
            throw new BusinessException(MdmErrorCode.MDM_CATEGORY_NOT_FOUND);
        }
        return toCategoryDto(category);
    }

    @Override
    @Transactional(readOnly = true)
    public Optional<MdCodeRuleDTO> getCodeRule(String typeCode) {
        String code = trimToNull(typeCode);
        if (code == null) {
            return Optional.empty();
        }
        MdCodeRule rule = codeRuleMapper.selectOne(new LambdaQueryWrapper<MdCodeRule>()
                .eq(MdCodeRule::getTypeCode, code));
        return Optional.ofNullable(rule).map(this::toCodeRuleDto);
    }

    @Override
    @Transactional(rollbackFor = Exception.class)
    @AuditLog(module = "mdm", action = AuditAction.CONFIG, mode = AuditMode.STRONG,
            objectType = "mdm_code_rule", objectId = "#p0.typeCode()", captureBefore = true, captureAfter = true,
            summary = "保存主数据编码规则")
    public MdCodeRuleDTO saveCodeRule(MdCodeRuleSaveCmd cmd) {
        if (cmd == null) {
            throw new BusinessException(ErrorCode.PARAM_INVALID, "命令不能为空");
        }
        MdType type = requireType(cmd.typeCode());
        if (!Boolean.TRUE.equals(type.getCodeRuleEnabled())) {
            throw new BusinessException(MdmErrorCode.MDM_CODE_RULE_INVALID, "类型未启用编码规则，不能启用规则");
        }
        MdCodeRuleTemplate.ParsedRule parsed = MdCodeRuleTemplate.parse(cmd.pattern(), cmd.prefix(),
                cmd.seqLength());
        if (cmd.dateFormat() != null && !cmd.dateFormat().isBlank()
                && !cmd.dateFormat().trim().equals(parsed.dateFormat())) {
            throw new BusinessException(MdmErrorCode.MDM_CODE_RULE_INVALID,
                    "日期格式与模板日期片段不一致: " + parsed.dateFormat());
        }
        long maxSequence = 1;
        for (int i = 0; i < parsed.seqLength(); i++) {
            maxSequence *= 10;
        }
        if (cmd.seqStart() < 1 || cmd.seqStart() >= maxSequence) {
            throw new BusinessException(MdmErrorCode.MDM_CODE_RULE_INVALID,
                    "序列起始值必须在 1–" + (maxSequence - 1) + " 之间");
        }
        if (cmd.seqStep() < 1) {
            throw new BusinessException(MdmErrorCode.MDM_CODE_RULE_INVALID, "序列步长必须大于 0");
        }
        TenantContext ctx = tenantCtxProvider.require();
        Instant now = Instant.now();
        MdCodeRule existing = codeRuleMapper.selectOne(new LambdaQueryWrapper<MdCodeRule>()
                .eq(MdCodeRule::getTypeId, type.getId()));
        MdCodeRule rule;
        if (cmd.id() == null) {
            if (existing != null) {
                throw new BusinessException(MdmErrorCode.MDM_CODE_RULE_INVALID, "该类型已存在编码规则，每类型至多一条");
            }
            rule = new MdCodeRule();
            rule.setId(idGenerator.nextId());
            rule.setTypeId(type.getId());
            rule.setTypeCode(type.getCode());
            rule.setVersion(0);
            rule.setDeleted(false);
            rule.setCreatedAt(now);
            rule.setCreatedBy(ctx.userId());
        } else {
            rule = codeRuleMapper.selectById(cmd.id());
            if (rule == null) {
                throw new BusinessException(MdmErrorCode.MDM_CODE_RULE_NOT_FOUND);
            }
            if (!type.getId().equals(rule.getTypeId())) {
                throw new BusinessException(MdmErrorCode.MDM_CODE_RULE_INVALID, "编码规则不属于该类型");
            }
        }
        rule.setPattern(parsed.pattern());
        rule.setPrefix(parsed.prefix());
        rule.setDateFormat(parsed.dateFormat());
        rule.setSeqLength(parsed.seqLength());
        rule.setSeqStart(cmd.seqStart());
        rule.setSeqStep(cmd.seqStep());
        rule.setAllowManual(cmd.allowManual());
        rule.setStatus(MdCodeRuleStatus.ENABLED.name());
        rule.setUpdatedAt(now);
        rule.setUpdatedBy(ctx.userId());
        try {
            if (cmd.id() == null) {
                codeRuleMapper.insert(rule);
            } else if (codeRuleMapper.updateById(rule) != 1) {
                throw new BusinessException(MdmErrorCode.MDM_VERSION_CONFLICT);
            }
        } catch (DuplicateKeyException e) {
            throw new BusinessException(MdmErrorCode.MDM_CODE_RULE_INVALID, "该类型已存在编码规则，每类型至多一条");
        }
        MdCodeRule saved = codeRuleMapper.selectOne(new LambdaQueryWrapper<MdCodeRule>()
                .eq(MdCodeRule::getTypeId, type.getId()));
        eventPublisher.publishTypeChanged(type, MdTypeChangeType.CODE_RULE_CHANGED, ctx.userId(), ctx.orgId(), now);
        return toCodeRuleDto(saved == null ? rule : saved);
    }

    @Override
    @Transactional(readOnly = true)
    public MdCategoryTreeDTO categoryTree(String typeCode) {
        MdType type = requireType(typeCode);
        LambdaQueryWrapper<MdCategory> wrapper = new LambdaQueryWrapper<>();
        wrapper.eq(MdCategory::getTypeId, type.getId())
                .orderByAsc(MdCategory::getSortOrder)
                .orderByAsc(MdCategory::getId);
        List<MdCategoryDTO> nodes = categoryMapper.selectList(wrapper).stream().map(this::toCategoryDto).toList();
        return new MdCategoryTreeDTO(type.getCode(), nodes);
    }

    @Override
    @Transactional(rollbackFor = Exception.class)
    @AuditLog(module = "mdm", action = AuditAction.CONFIG, mode = AuditMode.STRONG,
            objectType = "mdm_type", objectId = "#p0.code()", captureBefore = true, captureAfter = true,
            summary = "保存主数据类型")
    public long saveType(MdTypeSaveCmd cmd) {
        if (cmd == null) {
            throw new BusinessException(ErrorCode.PARAM_INVALID, "命令不能为空");
        }
        String code = trimToNull(cmd.code());
        if (code == null || !TYPE_CODE.matcher(code).matches()) {
            throw new BusinessException(ErrorCode.PARAM_INVALID, "类型编码非法");
        }
        String name = trimToNull(cmd.name());
        if (name == null || name.length() > 128) {
            throw new BusinessException(ErrorCode.PARAM_INVALID, "类型名称非法");
        }
        String description = trimToNull(cmd.description());
        if (description != null && description.length() > 500) {
            throw new BusinessException(ErrorCode.PARAM_INVALID, "类型说明超长");
        }
        if (cmd.maintainScope() == null) {
            throw new BusinessException(ErrorCode.PARAM_INVALID, "维护范围不能为空");
        }
        List<String> dedupKeys = normalizeDedupKeys(cmd.dedupKeys());
        TenantContext ctx = tenantCtxProvider.require();
        Instant now = Instant.now();
        MdType existing = null;
        if (cmd.id() != null) {
            existing = typeMapper.selectById(cmd.id());
            if (existing == null) {
                throw new BusinessException(MdmErrorCode.MDM_TYPE_NOT_FOUND);
            }
            if (!existing.getCode().equals(code)) {
                throw new BusinessException(ErrorCode.PARAM_INVALID, "类型编码不可修改");
            }
            if (existing.getMaintainScope() == null
                    || !existing.getMaintainScope().equals(cmd.maintainScope().name())) {
                throw new BusinessException(ErrorCode.PARAM_INVALID, "维护范围不可修改");
            }
        }
        MdType duplicate = typeMapper.selectOne(new LambdaQueryWrapper<MdType>().eq(MdType::getCode, code));
        if (duplicate != null && (cmd.id() == null || !duplicate.getId().equals(cmd.id()))) {
            throw new BusinessException(MdmErrorCode.MDM_TYPE_CODE_DUPLICATE);
        }
        MdCodeRule existingRule = existing == null ? null : codeRuleMapper.selectOne(
                new LambdaQueryWrapper<MdCodeRule>().eq(MdCodeRule::getTypeId, existing.getId()));
        if (cmd.codeRuleEnabled() && (existing == null || existingRule == null)) {
            throw new BusinessException(MdmErrorCode.MDM_CODE_RULE_NOT_FOUND);
        }
        Long typeIdForKeys = existing == null ? null : existing.getId();
        validateDedupKeys(typeIdForKeys, dedupKeys);
        String dedupJson = JsonUtils.toJson(dedupKeys);
        if (existing == null) {
            MdType type = new MdType();
            type.setId(idGenerator.nextId());
            type.setCode(code);
            type.setName(name);
            type.setDescription(description);
            type.setMaintainScope(cmd.maintainScope().name());
            type.setApprovalRequired(cmd.approvalRequired());
            type.setDedupEnabled(cmd.dedupEnabled());
            type.setDedupKeys(dedupJson);
            type.setCodeRuleEnabled(cmd.codeRuleEnabled());
            type.setStatus(STATUS_ENABLED);
            type.setVersion(0);
            type.setDeleted(false);
            type.setCreatedAt(now);
            type.setCreatedBy(ctx.userId());
            type.setUpdatedAt(now);
            type.setUpdatedBy(ctx.userId());
            try {
                typeMapper.insert(type);
            } catch (DuplicateKeyException e) {
                throw new BusinessException(MdmErrorCode.MDM_TYPE_CODE_DUPLICATE);
            }
            eventPublisher.publishTypeChanged(type, MdTypeChangeType.TYPE_CREATED, ctx.userId(), ctx.orgId(), now);
            return type.getId();
        }
        existing.setName(name);
        existing.setDescription(description);
        existing.setApprovalRequired(cmd.approvalRequired());
        existing.setDedupEnabled(cmd.dedupEnabled());
        existing.setDedupKeys(dedupJson);
        existing.setCodeRuleEnabled(cmd.codeRuleEnabled());
        existing.setUpdatedAt(now);
        existing.setUpdatedBy(ctx.userId());
        try {
            if (typeMapper.updateById(existing) != 1) {
                throw new BusinessException(MdmErrorCode.MDM_VERSION_CONFLICT);
            }
        } catch (DuplicateKeyException e) {
            throw new BusinessException(MdmErrorCode.MDM_TYPE_CODE_DUPLICATE);
        }
        if (existingRule != null) {
            String targetStatus = cmd.codeRuleEnabled()
                    ? MdCodeRuleStatus.ENABLED.name() : MdCodeRuleStatus.DISABLED.name();
            if (!targetStatus.equals(existingRule.getStatus())) {
                existingRule.setStatus(targetStatus);
                existingRule.setUpdatedAt(now);
                existingRule.setUpdatedBy(ctx.userId());
                codeRuleMapper.updateById(existingRule);
            }
        }
        eventPublisher.publishTypeChanged(existing, MdTypeChangeType.TYPE_UPDATED, ctx.userId(), ctx.orgId(), now);
        return existing.getId();
    }

    @Override
    @Transactional(rollbackFor = Exception.class)
    @AuditLog(module = "mdm", action = AuditAction.CONFIG, mode = AuditMode.STRONG,
            objectType = "mdm_type", objectId = "#p0", captureBefore = true, captureAfter = true,
            summary = "变更主数据类型状态")
    public void setTypeStatus(String typeCode, boolean enabled) {
        MdType type = requireType(typeCode);
        String target = enabled ? STATUS_ENABLED : STATUS_DISABLED;
        if (target.equals(type.getStatus())) {
            return;
        }
        TenantContext ctx = tenantCtxProvider.require();
        Instant now = Instant.now();
        type.setStatus(target);
        type.setUpdatedAt(now);
        type.setUpdatedBy(ctx.userId());
        if (typeMapper.updateById(type) != 1) {
            throw new BusinessException(MdmErrorCode.MDM_VERSION_CONFLICT);
        }
        eventPublisher.publishTypeChanged(type, enabled ? MdTypeChangeType.TYPE_UPDATED : MdTypeChangeType.TYPE_DISABLED,
                ctx.userId(), ctx.orgId(), now);
    }

    @Transactional(rollbackFor = Exception.class)
    @AuditLog(module = "mdm", action = AuditAction.CONFIG, mode = AuditMode.STRONG,
            objectType = "mdm_type", objectId = "#p0", captureBefore = true, captureAfter = true,
            summary = "删除主数据类型")
    public void deleteType(String typeCode) {
        MdType type = requireType(typeCode);
        if (usageCheck.typeHasInstances(type.getId())) {
            throw new BusinessException(MdmErrorCode.MDM_TYPE_HAS_INSTANCE);
        }
        TenantContext ctx = tenantCtxProvider.require();
        Instant now = Instant.now();
        type.setUpdatedAt(now);
        type.setUpdatedBy(ctx.userId());
        if (typeMapper.updateById(type) != 1) {
            throw new BusinessException(MdmErrorCode.MDM_VERSION_CONFLICT);
        }
        eventPublisher.publishTypeChanged(type, MdTypeChangeType.TYPE_UPDATED, ctx.userId(), ctx.orgId(), now);
        typeMapper.deleteById(type.getId());
    }

    @Override
    @Transactional(rollbackFor = Exception.class)
    @AuditLog(module = "mdm", action = AuditAction.CONFIG, mode = AuditMode.STRONG,
            objectType = "mdm_attribute", objectId = "#p0.typeCode() + ':' + #p0.attrCode()",
            captureBefore = true, captureAfter = true, summary = "保存主数据属性")
    public long saveAttribute(MdAttributeSaveCmd cmd) {
        if (cmd == null) {
            throw new BusinessException(ErrorCode.PARAM_INVALID, "命令不能为空");
        }
        String typeCode = trimToNull(cmd.typeCode());
        String attrCode = trimToNull(cmd.attrCode());
        if (typeCode == null || attrCode == null || !ATTR_CODE.matcher(attrCode).matches()) {
            throw new BusinessException(ErrorCode.PARAM_INVALID, "属性编码非法");
        }
        MdType type = requireType(typeCode);
        String name = trimToNull(cmd.name());
        if (name == null || name.length() > 128) {
            throw new BusinessException(ErrorCode.PARAM_INVALID, "属性名称非法");
        }
        if (cmd.dataType() == null) {
            throw new BusinessException(ErrorCode.PARAM_INVALID, "数据类型不能为空");
        }
        String unit = trimToNull(cmd.unit());
        if (unit != null && unit.length() > 32) {
            throw new BusinessException(ErrorCode.PARAM_INVALID, "单位超长");
        }
        MdmAttributeValidator.validateDefinition(cmd.dataType(), cmd.validation());
        String defaultValue = blankToNull(cmd.defaultValue());
        MdmAttributeValidator.validateDefaultValue(cmd.dataType(), cmd.validation(), defaultValue);
        String validationJson = JsonUtils.toJson(cmd.validation() == null ? Map.of() : cmd.validation());
        MdAttribute existing = null;
        if (cmd.id() != null) {
            existing = attributeMapper.selectById(cmd.id());
            if (existing == null || !Objects.equals(existing.getTypeCode(), type.getCode())) {
                throw new BusinessException(MdmErrorCode.MDM_ATTRIBUTE_NOT_FOUND);
            }
            if (!existing.getAttrCode().equals(attrCode)) {
                throw new BusinessException(ErrorCode.PARAM_INVALID, "属性编码不可修改");
            }
        }
        MdAttribute duplicate = attributeMapper.selectOne(new LambdaQueryWrapper<MdAttribute>()
                .eq(MdAttribute::getTypeId, type.getId())
                .eq(MdAttribute::getAttrCode, attrCode));
        if (duplicate != null && (cmd.id() == null || !duplicate.getId().equals(cmd.id()))) {
            throw new BusinessException(MdmErrorCode.MDM_ATTRIBUTE_CODE_DUPLICATE);
        }
        boolean hasInstances = usageCheck.attributeHasInstances(type.getId(), attrCode);
        if (existing != null && hasInstances) {
            if (existing.getDataType() == null
                    || !existing.getDataType().equals(cmd.dataType().name())) {
                throw new BusinessException(MdmErrorCode.MDM_ATTRIBUTE_TYPE_CHANGE_FORBIDDEN);
            }
            if (!Boolean.valueOf(cmd.uniqueFlag()).equals(existing.getUniqueFlag())) {
                throw new BusinessException(MdmErrorCode.MDM_ATTRIBUTE_IN_USE);
            }
        }
        if (hasInstances && cmd.required()) {
            boolean needsDefault = existing == null
                    || !Boolean.TRUE.equals(existing.getRequired())
                    || trimToNull(existing.getDefaultValue()) == null;
            if (needsDefault && defaultValue == null) {
                throw new BusinessException(MdmErrorCode.MDM_ATTRIBUTE_IN_USE, "已有实例时必填属性必须提供默认值");
            }
        }
        TenantContext ctx = tenantCtxProvider.require();
        Instant now = Instant.now();
        if (existing == null) {
            MdAttribute attr = new MdAttribute();
            attr.setId(idGenerator.nextId());
            attr.setTypeId(type.getId());
            attr.setTypeCode(type.getCode());
            attr.setAttrCode(attrCode);
            attr.setName(name);
            attr.setDataType(cmd.dataType().name());
            attr.setRequired(cmd.required());
            attr.setUniqueFlag(cmd.uniqueFlag());
            attr.setEditable(cmd.editable());
            attr.setDefaultValue(defaultValue);
            attr.setValidation(validationJson);
            attr.setUnit(unit);
            attr.setSensitive(cmd.sensitive());
            attr.setIndexed(cmd.indexed());
            attr.setSortOrder(cmd.sortOrder());
            attr.setStatus(STATUS_ENABLED);
            attr.setVersion(0);
            attr.setDeleted(false);
            attr.setCreatedAt(now);
            attr.setCreatedBy(ctx.userId());
            attr.setUpdatedAt(now);
            attr.setUpdatedBy(ctx.userId());
            try {
                attributeMapper.insert(attr);
            } catch (DuplicateKeyException e) {
                throw new BusinessException(MdmErrorCode.MDM_ATTRIBUTE_CODE_DUPLICATE);
            }
            eventPublisher.publishTypeChanged(type, MdTypeChangeType.ATTRIBUTE_CHANGED, ctx.userId(), ctx.orgId(), now);
            return attr.getId();
        }
        existing.setName(name);
        existing.setDataType(cmd.dataType().name());
        existing.setRequired(cmd.required());
        existing.setUniqueFlag(cmd.uniqueFlag());
        existing.setEditable(cmd.editable());
        existing.setDefaultValue(defaultValue);
        existing.setValidation(validationJson);
        existing.setUnit(unit);
        existing.setSensitive(cmd.sensitive());
        existing.setIndexed(cmd.indexed());
        existing.setSortOrder(cmd.sortOrder());
        existing.setUpdatedAt(now);
        existing.setUpdatedBy(ctx.userId());
        try {
            if (attributeMapper.updateById(existing) != 1) {
                throw new BusinessException(MdmErrorCode.MDM_VERSION_CONFLICT);
            }
        } catch (DuplicateKeyException e) {
            throw new BusinessException(MdmErrorCode.MDM_ATTRIBUTE_CODE_DUPLICATE);
        }
        eventPublisher.publishTypeChanged(type, MdTypeChangeType.ATTRIBUTE_CHANGED, ctx.userId(), ctx.orgId(), now);
        return existing.getId();
    }

    @Override
    @Transactional(rollbackFor = Exception.class)
    @AuditLog(module = "mdm", action = AuditAction.CONFIG, mode = AuditMode.STRONG,
            objectType = "mdm_attribute", objectId = "#p0 + ':' + #p1", captureBefore = true, captureAfter = true,
            summary = "删除主数据属性")
    public void deleteAttribute(String typeCode, String attrCode) {
        MdType type = requireType(typeCode);
        MdAttribute attr = findAttribute(type.getId(), attrCode);
        if (attr == null) {
            throw new BusinessException(MdmErrorCode.MDM_ATTRIBUTE_NOT_FOUND);
        }
        if (usageCheck.attributeHasInstances(type.getId(), attr.getAttrCode())) {
            throw new BusinessException(MdmErrorCode.MDM_ATTRIBUTE_IN_USE);
        }
        TenantContext ctx = tenantCtxProvider.require();
        Instant now = Instant.now();
        attr.setUpdatedAt(now);
        attr.setUpdatedBy(ctx.userId());
        if (attributeMapper.updateById(attr) != 1) {
            throw new BusinessException(MdmErrorCode.MDM_VERSION_CONFLICT);
        }
        eventPublisher.publishTypeChanged(type, MdTypeChangeType.ATTRIBUTE_CHANGED, ctx.userId(), ctx.orgId(), now);
        attributeMapper.deleteById(attr.getId());
    }

    @Override
    @Transactional(rollbackFor = Exception.class)
    @AuditLog(module = "mdm", action = AuditAction.CONFIG, mode = AuditMode.STRONG,
            objectType = "mdm_category",
            objectId = "#p0.id() != null ? #p0.id().toString() : null", objectIdAfter = "#result.toString()",
            captureBefore = true, captureAfter = true, summary = "保存主数据分类")
    public long saveCategory(MdCategorySaveCmd cmd) {
        if (cmd == null) {
            throw new BusinessException(ErrorCode.PARAM_INVALID, "命令不能为空");
        }
        String typeCode = trimToNull(cmd.typeCode());
        String code = trimToNull(cmd.code());
        String name = trimToNull(cmd.name());
        if (typeCode == null) {
            throw new BusinessException(ErrorCode.PARAM_INVALID, "类型编码不能为空");
        }
        if (code == null || code.length() > 64) {
            throw new BusinessException(ErrorCode.PARAM_INVALID, "分类编码非法");
        }
        if (name == null || name.length() > 128) {
            throw new BusinessException(ErrorCode.PARAM_INVALID, "分类名称非法");
        }
        MdType type = requireType(typeCode);
        MdCategory existing = null;
        if (cmd.id() != null) {
            existing = categoryMapper.selectById(cmd.id());
            if (existing == null) {
                throw new BusinessException(MdmErrorCode.MDM_CATEGORY_NOT_FOUND);
            }
            if (!existing.getTypeCode().equals(type.getCode())) {
                throw new BusinessException(MdmErrorCode.MDM_CATEGORY_TYPE_MISMATCH);
            }
        }
        MdCategory parent = null;
        if (cmd.parentId() != null) {
            parent = categoryMapper.selectById(cmd.parentId());
            if (parent == null) {
                throw new BusinessException(MdmErrorCode.MDM_CATEGORY_NOT_FOUND);
            }
            if (!parent.getTypeCode().equals(type.getCode())) {
                throw new BusinessException(MdmErrorCode.MDM_CATEGORY_TYPE_MISMATCH);
            }
            if (existing != null && (parent.getId().equals(existing.getId())
                    || parent.getPath().contains("/" + existing.getId() + "/"))) {
                throw new BusinessException(ErrorCode.PARAM_INVALID, "父分类不能为自身或下级");
            }
        }
        long id = existing == null ? idGenerator.nextId() : existing.getId();
        String newPath = (parent == null ? "/" : parent.getPath()) + id + "/";
        if (depth(newPath) > MAX_CATEGORY_DEPTH) {
            throw new BusinessException(ErrorCode.PARAM_INVALID, "分类层级超过上限");
        }
        MdCategory duplicate = categoryMapper.selectOne(new LambdaQueryWrapper<MdCategory>()
                .eq(MdCategory::getTypeId, type.getId())
                .eq(MdCategory::getCode, code));
        if (duplicate != null && (existing == null || !duplicate.getId().equals(existing.getId()))) {
            throw new BusinessException(MdmErrorCode.MDM_CATEGORY_CODE_DUPLICATE);
        }
        TenantContext ctx = tenantCtxProvider.require();
        Instant now = Instant.now();
        List<MdCategory> descendants = List.of();
        if (existing != null && !existing.getPath().equals(newPath)) {
            descendants = categoryMapper.selectList(new LambdaQueryWrapper<MdCategory>()
                    .eq(MdCategory::getTypeId, type.getId())
                    .likeRight(MdCategory::getPath, existing.getPath()));
            int oldDepth = depth(existing.getPath());
            int newDepth = depth(newPath);
            for (MdCategory child : descendants) {
                if (child.getId().equals(existing.getId())) {
                    continue;
                }
                int descendantDepth = depth(child.getPath()) - oldDepth;
                if (newDepth + descendantDepth > MAX_CATEGORY_DEPTH) {
                    throw new BusinessException(ErrorCode.PARAM_INVALID, "分类层级超过上限");
                }
            }
        }
        if (existing == null) {
            MdCategory category = new MdCategory();
            category.setId(id);
            category.setTypeId(type.getId());
            category.setTypeCode(type.getCode());
            category.setParentId(cmd.parentId());
            category.setCode(code);
            category.setName(name);
            category.setPath(newPath);
            category.setSortOrder(cmd.sortOrder());
            category.setStatus(STATUS_ENABLED);
            category.setVersion(0);
            category.setDeleted(false);
            category.setCreatedAt(now);
            category.setCreatedBy(ctx.userId());
            category.setUpdatedAt(now);
            category.setUpdatedBy(ctx.userId());
            try {
                categoryMapper.insert(category);
            } catch (DuplicateKeyException e) {
                throw new BusinessException(MdmErrorCode.MDM_CATEGORY_CODE_DUPLICATE);
            }
            eventPublisher.publishTypeChanged(type, MdTypeChangeType.CATEGORY_CHANGED, ctx.userId(), ctx.orgId(), now);
            return category.getId();
        }
        for (MdCategory child : descendants) {
            if (child.getId().equals(existing.getId())) {
                continue;
            }
            String suffix = child.getPath().substring(existing.getPath().length());
            child.setPath(newPath + suffix);
            child.setUpdatedAt(now);
            child.setUpdatedBy(ctx.userId());
            if (categoryMapper.updateById(child) != 1) {
                throw new BusinessException(MdmErrorCode.MDM_VERSION_CONFLICT);
            }
        }
        existing.setParentId(cmd.parentId());
        existing.setCode(code);
        existing.setName(name);
        existing.setPath(newPath);
        existing.setSortOrder(cmd.sortOrder());
        existing.setUpdatedAt(now);
        existing.setUpdatedBy(ctx.userId());
        try {
            if (categoryMapper.updateById(existing) != 1) {
                throw new BusinessException(MdmErrorCode.MDM_VERSION_CONFLICT);
            }
        } catch (DuplicateKeyException e) {
            throw new BusinessException(MdmErrorCode.MDM_CATEGORY_CODE_DUPLICATE);
        }
        eventPublisher.publishTypeChanged(type, MdTypeChangeType.CATEGORY_CHANGED, ctx.userId(), ctx.orgId(), now);
        return existing.getId();
    }

    @Override
    @Transactional(rollbackFor = Exception.class)
    @AuditLog(module = "mdm", action = AuditAction.CONFIG, mode = AuditMode.STRONG,
            objectType = "mdm_category", objectId = "#p0", captureBefore = true, captureAfter = true,
            summary = "删除主数据分类")
    public void deleteCategory(long categoryId) {
        MdCategory category = categoryMapper.selectById(categoryId);
        if (category == null) {
            throw new BusinessException(MdmErrorCode.MDM_CATEGORY_NOT_FOUND);
        }
        MdType type = requireType(category.getTypeCode());
        Long children = categoryMapper.selectCount(new LambdaQueryWrapper<MdCategory>()
                .eq(MdCategory::getParentId, categoryId));
        if (children != null && children > 0) {
            throw new BusinessException(MdmErrorCode.MDM_CATEGORY_HAS_CHILDREN);
        }
        if (usageCheck.categoryHasInstances(categoryId)) {
            throw new BusinessException(MdmErrorCode.MDM_CATEGORY_HAS_INSTANCE);
        }
        TenantContext ctx = tenantCtxProvider.require();
        Instant now = Instant.now();
        category.setUpdatedAt(now);
        category.setUpdatedBy(ctx.userId());
        if (categoryMapper.updateById(category) != 1) {
            throw new BusinessException(MdmErrorCode.MDM_VERSION_CONFLICT);
        }
        eventPublisher.publishTypeChanged(type, MdTypeChangeType.CATEGORY_CHANGED, ctx.userId(), ctx.orgId(), now);
        categoryMapper.deleteById(categoryId);
    }

    private void validateDedupKeys(Long typeId, List<String> dedupKeys) {
        if (dedupKeys.size() > MAX_DEDUP_KEYS) {
            throw new BusinessException(ErrorCode.PARAM_INVALID, "查重属性最多 5 个");
        }
        if (dedupKeys.isEmpty()) {
            return;
        }
        Set<String> enabledCodes = new LinkedHashSet<>();
        if (typeId != null) {
            attributeMapper.selectList(new LambdaQueryWrapper<MdAttribute>()
                            .eq(MdAttribute::getTypeId, typeId)
                            .eq(MdAttribute::getStatus, STATUS_ENABLED))
                    .forEach(attr -> enabledCodes.add(attr.getAttrCode()));
        }
        for (String key : dedupKeys) {
            if (!enabledCodes.contains(key)) {
                throw new BusinessException(ErrorCode.PARAM_INVALID, "查重属性不存在或未启用: " + key);
            }
        }
    }

    private List<String> normalizeDedupKeys(List<String> raw) {
        if (raw == null) {
            return List.of();
        }
        List<String> result = new ArrayList<>();
        Set<String> seen = new LinkedHashSet<>();
        for (String item : raw) {
            String key = trimToNull(item);
            if (key == null || !ATTR_CODE.matcher(key).matches() || !seen.add(key)) {
                throw new BusinessException(ErrorCode.PARAM_INVALID, "查重属性编码非法或重复");
            }
            result.add(key);
        }
        return result;
    }

    private MdType requireType(String typeCode) {
        String code = trimToNull(typeCode);
        MdType type = code == null ? null : findByCode(code);
        if (type == null) {
            throw new BusinessException(MdmErrorCode.MDM_TYPE_NOT_FOUND);
        }
        return type;
    }

    private MdType findByCode(String code) {
        return typeMapper.selectOne(new LambdaQueryWrapper<MdType>().eq(MdType::getCode, code));
    }

    private MdAttribute findAttribute(long typeId, String attrCode) {
        if (attrCode == null) {
            return null;
        }
        return attributeMapper.selectOne(new LambdaQueryWrapper<MdAttribute>()
                .eq(MdAttribute::getTypeId, typeId)
                .eq(MdAttribute::getAttrCode, attrCode.trim()));
    }

    private MdTypeDTO toTypeDto(MdType type) {
        List<String> keys = type.getDedupKeys() == null || type.getDedupKeys().isBlank()
                ? List.of() : JsonUtils.toList(type.getDedupKeys(), String.class);
        return new MdTypeDTO(type.getId(), type.getCode(), type.getName(), type.getDescription(),
                type.getMaintainScope() == null ? null : MaintainScope.valueOf(type.getMaintainScope()),
                Boolean.TRUE.equals(type.getApprovalRequired()), Boolean.TRUE.equals(type.getDedupEnabled()),
                keys, Boolean.TRUE.equals(type.getCodeRuleEnabled()), type.getStatus(),
                type.getVersion() == null ? 0 : type.getVersion(), type.getUpdatedAt());
    }

    private MdAttributeDTO toAttributeDto(MdAttribute attr) {
        Map<String, Object> validation = attr.getValidation() == null || attr.getValidation().isBlank()
                ? Map.of() : JsonUtils.toMap(attr.getValidation());
        return new MdAttributeDTO(attr.getId(), attr.getTypeCode(), attr.getAttrCode(), attr.getName(),
                attr.getDataType() == null ? null : MdAttrDataType.valueOf(attr.getDataType()),
                Boolean.TRUE.equals(attr.getRequired()), Boolean.TRUE.equals(attr.getUniqueFlag()),
                Boolean.TRUE.equals(attr.getEditable()), attr.getDefaultValue(), validation, attr.getUnit(),
                Boolean.TRUE.equals(attr.getSensitive()), Boolean.TRUE.equals(attr.getIndexed()),
                attr.getSortOrder() == null ? 0 : attr.getSortOrder(), attr.getStatus(),
                attr.getVersion() == null ? 0 : attr.getVersion());
    }

    private MdCategoryDTO toCategoryDto(MdCategory category) {
        return new MdCategoryDTO(category.getId(), category.getTypeCode(), category.getParentId(),
                category.getCode(), category.getName(), category.getPath(),
                category.getSortOrder() == null ? 0 : category.getSortOrder(), category.getStatus(),
                category.getVersion() == null ? 0 : category.getVersion());
    }

    private MdCodeRuleDTO toCodeRuleDto(MdCodeRule rule) {
        return new MdCodeRuleDTO(rule.getId(), rule.getTypeCode(), rule.getPattern(), rule.getPrefix(),
                rule.getDateFormat(), rule.getSeqLength() == null ? 0 : rule.getSeqLength(),
                rule.getSeqStart() == null ? 0L : rule.getSeqStart(),
                rule.getSeqStep() == null ? 0 : rule.getSeqStep(),
                Boolean.TRUE.equals(rule.getAllowManual()), rule.getStatus());
    }

    private static int depth(String path) {
        if (path == null) {
            return 0;
        }
        int count = 0;
        for (String segment : path.split("/")) {
            if (!segment.isBlank()) {
                count++;
            }
        }
        return count;
    }

    private static String trimToNull(String value) {
        if (value == null) {
            return null;
        }
        String trimmed = value.trim();
        return trimmed.isEmpty() ? null : trimmed;
    }

    private static String blankToNull(String value) {
        return trimToNull(value);
    }
}
