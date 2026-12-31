package com.eaio.portal.application;

import java.time.Instant;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.HashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.UUID;

import com.baomidou.mybatisplus.core.toolkit.Wrappers;
import com.eaio.audit.api.AuditAction;
import com.eaio.audit.api.AuditApi;
import com.eaio.audit.api.AuditResult;
import com.eaio.audit.api.AuditSource;
import com.eaio.audit.api.dto.AuditEventCmd;
import com.eaio.common.exception.BusinessException;
import com.eaio.common.id.IdGenerator;
import com.eaio.iam.api.PermissionApi;
import com.eaio.iam.api.TenantCtxProvider;
import com.eaio.portal.api.PortalErrorCode;
import com.eaio.portal.api.dto.QuickEntryDTO;
import com.eaio.portal.api.dto.QuickEntrySaveCmd;
import com.eaio.portal.infrastructure.persistence.entity.QuickEntryEntity;
import com.eaio.portal.infrastructure.persistence.mapper.QuickEntryMapper;
import com.eaio.portal.support.PortalProperties;
import org.springframework.boot.autoconfigure.condition.ConditionalOnProperty;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

@Service
@ConditionalOnProperty(name = "spring.datasource.url")
public class QuickEntryService {

    private static final List<String> ROUTE_PREFIXES = List.of(
            "/oa", "/iam", "/platform", "/portal", "/approval", "/mdm", "/audit", "/workflow");
    private static final String OBJECT_TYPE = "PORTAL_QUICK_ENTRY";

    private final QuickEntryMapper quickEntryMapper;
    private final PermissionApi permissionApi;
    private final TenantCtxProvider tenantCtxProvider;
    private final AuditApi auditApi;
    private final IdGenerator idGenerator;
    private final PortalProperties properties;

    public QuickEntryService(QuickEntryMapper quickEntryMapper, PermissionApi permissionApi,
            TenantCtxProvider tenantCtxProvider, AuditApi auditApi, IdGenerator idGenerator,
            PortalProperties properties) {
        this.quickEntryMapper = quickEntryMapper;
        this.permissionApi = permissionApi;
        this.tenantCtxProvider = tenantCtxProvider;
        this.auditApi = auditApi;
        this.idGenerator = idGenerator;
        this.properties = properties;
    }

    public static boolean isValidRoute(String route) {
        if (route == null || route.isBlank() || route.length() > 256 || !route.startsWith("/")
                || route.contains("//") || route.contains("http://") || route.contains("https://")) {
            return false;
        }
        return ROUTE_PREFIXES.stream().anyMatch(prefix -> route.equals(prefix) || route.startsWith(prefix + "/"));
    }

    public List<QuickEntryDTO> getQuickEntries() {
        long userId = tenantCtxProvider.require().userId();
        return toDTOs(findAll(userId));
    }

    @Transactional(rollbackFor = Exception.class)
    public void saveQuickEntries(List<QuickEntrySaveCmd> entries) {
        long userId = tenantCtxProvider.require().userId();
        List<QuickEntrySaveCmd> cmds = entries == null ? List.of() : entries;
        validate(userId, cmds);

        Instant now = Instant.now();
        Map<Long, QuickEntryEntity> existing = new HashMap<>();
        for (QuickEntryEntity entity : findAll(userId)) {
            existing.put(entity.getId(), entity);
        }
        for (QuickEntrySaveCmd cmd : cmds) {
            if (cmd.id() != null && !existing.containsKey(cmd.id())) {
                throw new BusinessException(PortalErrorCode.QUICK_ENTRY_NOT_FOUND);
            }
        }
        Set<Long> keptIds = new HashSet<>();
        for (QuickEntrySaveCmd cmd : cmds) {
            if (cmd.id() != null) {
                keptIds.add(cmd.id());
            }
        }
        for (QuickEntryEntity entity : existing.values()) {
            if (!keptIds.contains(entity.getId())) {
                entity.setDeleted(true);
                entity.setUpdatedAt(now);
                entity.setUpdatedBy(userId);
                quickEntryMapper.deleteById(entity.getId());
            }
        }
        for (QuickEntryEntity entity : existing.values()) {
            if (keptIds.contains(entity.getId())) {
                entity.setRoute("__tmp:" + entity.getId());
                quickEntryMapper.updateById(entity);
            }
        }
        for (int i = 0; i < cmds.size(); i++) {
            QuickEntrySaveCmd cmd = cmds.get(i);
            QuickEntryEntity entity = cmd.id() == null ? null : existing.get(cmd.id());
            boolean isNew = entity == null;
            if (entity == null) {
                entity = new QuickEntryEntity();
                entity.setId(idGenerator.nextId());
                entity.setUserId(userId);
                entity.setCreatedAt(now);
                entity.setCreatedBy(userId);
                entity.setVersion(0);
                entity.setDeleted(false);
            }
            entity.setName(cmd.name());
            entity.setIcon(cmd.icon());
            entity.setRoute(cmd.route());
            entity.setPermission(cmd.permission());
            entity.setSortOrder(i);
            entity.setUpdatedAt(now);
            entity.setUpdatedBy(userId);
            if (isNew) {
                quickEntryMapper.insert(entity);
            } else {
                quickEntryMapper.updateById(entity);
            }
        }
        recordAudit(userId, AuditAction.UPDATE, "保存快捷入口", Map.of("count", cmds.size()));
    }

    @Transactional(rollbackFor = Exception.class)
    public void deleteQuickEntry(Long id) {
        if (id == null || id <= 0L) {
            throw new BusinessException(PortalErrorCode.QUICK_ENTRY_NOT_FOUND);
        }
        long userId = tenantCtxProvider.require().userId();
        QuickEntryEntity entity = quickEntryMapper.selectOne(Wrappers.<QuickEntryEntity>lambdaQuery()
                .eq(QuickEntryEntity::getId, id)
                .eq(QuickEntryEntity::getUserId, userId)
                .eq(QuickEntryEntity::getDeleted, false));
        if (entity == null) {
            throw new BusinessException(PortalErrorCode.QUICK_ENTRY_NOT_FOUND);
        }
        Instant now = Instant.now();
        entity.setDeleted(true);
        entity.setUpdatedAt(now);
        entity.setUpdatedBy(userId);
        quickEntryMapper.deleteById(entity.getId());
        recordAudit(userId, AuditAction.DELETE, "删除快捷入口", Map.of("id", id, "name", entity.getName()));
    }

    private void validate(long userId, List<QuickEntrySaveCmd> cmds) {
        if (cmds.size() > properties.getQuickEntry().getMaxCount()) {
            throw new BusinessException(PortalErrorCode.QUICK_ENTRY_DUPLICATE);
        }
        Set<String> routes = new HashSet<>();
        Set<Long> ids = new HashSet<>();
        for (QuickEntrySaveCmd cmd : cmds) {
            if (cmd == null || cmd.name() == null || cmd.name().isBlank() || cmd.name().length() > 64
                    || !isValidRoute(cmd.route())
                    || (cmd.icon() != null && cmd.icon().length() > 64)
                    || (cmd.permission() != null && cmd.permission().length() > 128)
                    || !routes.add(cmd.route())
                    || (cmd.id() != null && !ids.add(cmd.id()))) {
                throw new BusinessException(PortalErrorCode.QUICK_ENTRY_DUPLICATE);
            }
            if (cmd.permission() != null && !cmd.permission().isBlank()
                    && !permissionApi.check(userId, cmd.permission())) {
                throw new BusinessException(PortalErrorCode.QUICK_ENTRY_FORBIDDEN);
            }
        }
    }

    private List<QuickEntryEntity> findAll(long userId) {
        return quickEntryMapper.selectList(Wrappers.<QuickEntryEntity>lambdaQuery()
                .eq(QuickEntryEntity::getUserId, userId)
                .eq(QuickEntryEntity::getDeleted, false)
                .orderByAsc(QuickEntryEntity::getSortOrder));
    }

    private List<QuickEntryDTO> toDTOs(List<QuickEntryEntity> entities) {
        List<QuickEntryDTO> result = new ArrayList<>(entities.size());
        for (QuickEntryEntity entity : entities) {
            result.add(new QuickEntryDTO(entity.getId(), entity.getName(), entity.getIcon(), entity.getRoute(),
                    entity.getPermission(), entity.getSortOrder() == null ? 0 : entity.getSortOrder()));
        }
        return result;
    }

    private void recordAudit(long userId, AuditAction action, String summary, Map<String, Object> after) {
        auditApi.record(new AuditEventCmd(UUID.randomUUID(), "portal:quickEntry:" + userId, Instant.now(),
                userId, null, tenantCtxProvider.current().map(ctx -> ctx.orgId()).orElse(null),
                "portal", action, OBJECT_TYPE, String.valueOf(userId), summary,
                null, after, AuditResult.SUCCESS, null, null, null, null, null, null, null, AuditSource.SYNC));
    }
}
