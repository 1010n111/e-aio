package com.eaio.iam.application.rbac;

import com.baomidou.mybatisplus.core.conditions.query.LambdaQueryWrapper;
import com.baomidou.mybatisplus.core.conditions.update.LambdaUpdateWrapper;
import com.eaio.common.exception.BusinessException;
import com.eaio.common.id.IdGenerator;
import com.eaio.iam.api.IamErrorCode;
import com.eaio.iam.api.dto.FieldPermissionDTO;
import com.eaio.iam.api.dto.FieldPermissionListQuery;
import com.eaio.iam.api.dto.FieldPermissionSaveCmd;
import com.eaio.iam.application.context.TenantContextHolder;
import com.eaio.iam.infrastructure.persistence.entity.FieldPermission;
import com.eaio.iam.infrastructure.persistence.entity.Role;
import com.eaio.iam.infrastructure.persistence.mapper.FieldPermissionMapper;
import com.eaio.iam.infrastructure.persistence.mapper.RoleMapper;
import org.springframework.boot.autoconfigure.condition.ConditionalOnProperty;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.time.Instant;
import java.util.List;
import java.util.Set;

@Service
@ConditionalOnProperty(name = "spring.datasource.url")
public class FieldPermissionServiceImpl {

    private static final Set<String> MASK_TYPES = Set.of("NONE", "PHONE", "ID_CARD", "BANK_CARD",
            "EMAIL", "NAME", "FULL");

    private final FieldPermissionMapper fieldPermissionMapper;
    private final RoleMapper roleMapper;
    private final IdGenerator idGenerator;

    public FieldPermissionServiceImpl(FieldPermissionMapper fieldPermissionMapper, RoleMapper roleMapper,
                                      IdGenerator idGenerator) {
        this.fieldPermissionMapper = fieldPermissionMapper;
        this.roleMapper = roleMapper;
        this.idGenerator = idGenerator;
    }

    public List<FieldPermissionDTO> list(FieldPermissionListQuery query) {
        LambdaQueryWrapper<FieldPermission> wrapper = new LambdaQueryWrapper<FieldPermission>()
                .eq(FieldPermission::getDeleted, false);
        if (query != null) {
            if (query.roleId() != null) {
                wrapper.eq(FieldPermission::getRoleId, query.roleId());
            }
            if (query.resourceCode() != null && !query.resourceCode().isBlank()) {
                wrapper.eq(FieldPermission::getResourceCode, query.resourceCode());
            }
        }
        wrapper.orderByAsc(FieldPermission::getResourceCode).orderByAsc(FieldPermission::getFieldName);
        return fieldPermissionMapper.selectList(wrapper).stream().map(this::toDto).toList();
    }

    @Transactional
    public void save(FieldPermissionSaveCmd cmd) {
        validateMaskType(cmd.maskType());
        Long operator = currentUserId();
        Instant now = Instant.now();
        FieldPermission byId = cmd.id() == null ? null : fieldPermissionMapper.selectById(cmd.id());
        if (byId != null && Boolean.TRUE.equals(byId.getDeleted())) {
            byId = null;
        }
        if (cmd.items() != null && !cmd.items().isEmpty()) {
            Long roleId = resolveRoleId(byId, cmd.id());
            for (FieldPermissionDTO item : cmd.items()) {
                if (item == null || item.resourceCode() == null || item.resourceCode().isBlank()
                        || item.fieldName() == null || item.fieldName().isBlank()) {
                    throw new BusinessException(IamErrorCode.AUTHZ_CONFIG_INVALID, "资源编码与字段名必填");
                }
                validateMaskType(item.maskType());
                upsert(roleId, item.resourceCode().trim(), item.fieldName().trim(),
                        item.visible(), item.editable(), item.maskType() == null ? "NONE" : item.maskType(),
                        operator, now);
            }
            return;
        }
        if (cmd.resourceCode() == null || cmd.resourceCode().isBlank()
                || cmd.fieldName() == null || cmd.fieldName().isBlank()) {
            throw new BusinessException(IamErrorCode.AUTHZ_CONFIG_INVALID, "资源编码与字段名必填");
        }
        String resourceCode = cmd.resourceCode().trim();
        String fieldName = cmd.fieldName().trim();
        if (byId != null) {
            LambdaUpdateWrapper<FieldPermission> update = new LambdaUpdateWrapper<FieldPermission>()
                    .eq(FieldPermission::getId, byId.getId())
                    .set(FieldPermission::getResourceCode, resourceCode)
                    .set(FieldPermission::getFieldName, fieldName)
                    .set(FieldPermission::getUpdatedAt, now)
                    .set(FieldPermission::getUpdatedBy, operator);
            if (cmd.visible() != null) {
                update.set(FieldPermission::getVisible, cmd.visible());
            }
            if (cmd.editable() != null) {
                update.set(FieldPermission::getEditable, cmd.editable());
            }
            if (cmd.maskType() != null) {
                update.set(FieldPermission::getMaskType, cmd.maskType());
            }
            fieldPermissionMapper.update(null, update);
            return;
        }
        Long roleId = resolveRoleId(null, cmd.id());
        upsert(roleId, resourceCode, fieldName,
                cmd.visible() == null || cmd.visible(),
                cmd.editable() != null && cmd.editable(),
                cmd.maskType() == null ? "NONE" : cmd.maskType(), operator, now);
    }

    @Transactional
    public void del(long id) {
        FieldPermission existing = fieldPermissionMapper.selectById(id);
        if (existing == null || Boolean.TRUE.equals(existing.getDeleted())) {
            throw new BusinessException(IamErrorCode.PERMISSION_NOT_FOUND, "字段权限不存在");
        }
        fieldPermissionMapper.update(null, new LambdaUpdateWrapper<FieldPermission>()
                .eq(FieldPermission::getId, id)
                .set(FieldPermission::getDeleted, true)
                .set(FieldPermission::getUpdatedAt, Instant.now())
                .set(FieldPermission::getUpdatedBy, currentUserId()));
    }

    private Long resolveRoleId(FieldPermission byId, Long cmdId) {
        if (byId != null) {
            return byId.getRoleId();
        }
        if (cmdId == null) {
            throw new BusinessException(IamErrorCode.AUTHZ_CONFIG_INVALID, "缺少角色标识");
        }
        Role role = roleMapper.selectById(cmdId);
        if (role == null || Boolean.TRUE.equals(role.getDeleted())) {
            throw new BusinessException(IamErrorCode.ROLE_NOT_FOUND);
        }
        return cmdId;
    }

    private void upsert(Long roleId, String resourceCode, String fieldName, Boolean visible,
                        Boolean editable, String maskType, Long operator, Instant now) {
        FieldPermission existing = fieldPermissionMapper.selectOne(new LambdaQueryWrapper<FieldPermission>()
                .eq(FieldPermission::getRoleId, roleId)
                .eq(FieldPermission::getResourceCode, resourceCode)
                .eq(FieldPermission::getFieldName, fieldName)
                .eq(FieldPermission::getDeleted, false).last("LIMIT 1"));
        if (existing != null) {
            LambdaUpdateWrapper<FieldPermission> update = new LambdaUpdateWrapper<FieldPermission>()
                    .eq(FieldPermission::getId, existing.getId())
                    .set(FieldPermission::getUpdatedAt, now)
                    .set(FieldPermission::getUpdatedBy, operator);
            if (visible != null) {
                update.set(FieldPermission::getVisible, visible);
            }
            if (editable != null) {
                update.set(FieldPermission::getEditable, editable);
            }
            if (maskType != null) {
                update.set(FieldPermission::getMaskType, maskType);
            }
            fieldPermissionMapper.update(null, update);
            return;
        }
        FieldPermission row = new FieldPermission();
        row.setId(idGenerator.nextId());
        row.setRoleId(roleId);
        row.setResourceCode(resourceCode);
        row.setFieldName(fieldName);
        row.setVisible(visible == null || visible);
        row.setEditable(editable != null && editable);
        row.setMaskType(maskType == null ? "NONE" : maskType);
        row.setCreatedAt(now);
        row.setCreatedBy(operator);
        row.setUpdatedAt(now);
        row.setUpdatedBy(operator);
        row.setVersion(0);
        row.setDeleted(false);
        fieldPermissionMapper.insert(row);
    }

    private FieldPermissionDTO toDto(FieldPermission row) {
        return new FieldPermissionDTO(row.getResourceCode(), row.getFieldName(),
                Boolean.TRUE.equals(row.getVisible()), Boolean.TRUE.equals(row.getEditable()),
                row.getMaskType() == null ? "NONE" : row.getMaskType());
    }

    private static void validateMaskType(String maskType) {
        if (maskType != null && !MASK_TYPES.contains(maskType)) {
            throw new BusinessException(IamErrorCode.AUTHZ_CONFIG_INVALID, "脱敏类型不合法");
        }
    }

    private static Long currentUserId() {
        return TenantContextHolder.get() == null ? null : TenantContextHolder.get().userId();
    }
}
