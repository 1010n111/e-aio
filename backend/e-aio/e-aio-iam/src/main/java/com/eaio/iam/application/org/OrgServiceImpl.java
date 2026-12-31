package com.eaio.iam.application.org;

import com.baomidou.mybatisplus.core.conditions.query.LambdaQueryWrapper;
import com.baomidou.mybatisplus.core.conditions.update.LambdaUpdateWrapper;
import com.baomidou.mybatisplus.core.metadata.IPage;
import com.baomidou.mybatisplus.extension.plugins.pagination.Page;
import com.eaio.common.api.PageResult;
import com.eaio.common.exception.BusinessException;
import com.eaio.common.id.IdGenerator;
import com.eaio.common.json.JsonUtils;
import com.eaio.iam.api.IamErrorCode;
import com.eaio.iam.api.OrgApi;
import com.eaio.iam.api.OrgLifecycleApi;
import com.eaio.iam.api.TenantCtxProvider;
import com.eaio.iam.api.events.OrgLifecycleChangedEvent;
import com.eaio.iam.api.dto.OrgDeregisterPreviewDTO;
import com.eaio.iam.api.dto.OrgLifecycleDTO;
import com.eaio.iam.api.dto.OrgMoveCmd;
import com.eaio.iam.api.dto.OrgNodeDTO;
import com.eaio.iam.api.dto.OrgQuery;
import com.eaio.iam.api.dto.OrgSaveCmd;
import com.eaio.iam.api.dto.OrgTreeDTO;
import com.eaio.iam.api.dto.TenantContext;
import com.eaio.iam.application.event.OutboxWriter;
import com.eaio.iam.infrastructure.persistence.entity.AccessGrant;
import com.eaio.iam.infrastructure.persistence.entity.AuthSession;
import com.eaio.iam.infrastructure.persistence.entity.OrgLifecycleLog;
import com.eaio.iam.infrastructure.persistence.entity.OrgNode;
import com.eaio.iam.infrastructure.persistence.entity.OrgNodePath;
import com.eaio.iam.infrastructure.persistence.entity.UserOrg;
import com.eaio.iam.infrastructure.persistence.entity.UserRole;
import com.eaio.iam.infrastructure.persistence.mapper.AccessGrantMapper;
import com.eaio.iam.infrastructure.persistence.mapper.AuthSessionMapper;
import com.eaio.iam.infrastructure.persistence.mapper.OrgLifecycleLogMapper;
import com.eaio.iam.infrastructure.persistence.mapper.OrgNodeMapper;
import com.eaio.iam.infrastructure.persistence.mapper.OrgNodePathMapper;
import com.eaio.iam.infrastructure.persistence.mapper.UserOrgMapper;
import com.eaio.iam.infrastructure.persistence.mapper.UserRoleMapper;
import org.springframework.boot.autoconfigure.condition.ConditionalOnProperty;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.time.Instant;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.HashSet;
import java.util.List;
import java.util.Optional;
import java.util.Set;
import java.util.UUID;

@Service
@ConditionalOnProperty(name = "spring.datasource.url")
public class OrgServiceImpl implements OrgApi, OrgLifecycleApi {

    private static final int MAX_DEPTH = 10;
    private static final int MAX_SUBTREE_MOVE = 5000;

    private final OrgNodeMapper nodeMapper;
    private final OrgNodePathMapper pathMapper;
    private final OrgLifecycleLogMapper lifecycleLogMapper;
    private final UserOrgMapper userOrgMapper;
    private final UserRoleMapper userRoleMapper;
    private final AuthSessionMapper sessionMapper;
    private final AccessGrantMapper accessGrantMapper;
    private final OutboxWriter outboxWriter;
    private final IdGenerator idGenerator;
    private final TenantCtxProvider tenantCtxProvider;

    public OrgServiceImpl(OrgNodeMapper nodeMapper, OrgNodePathMapper pathMapper,
                          OrgLifecycleLogMapper lifecycleLogMapper, UserOrgMapper userOrgMapper,
                          UserRoleMapper userRoleMapper, AuthSessionMapper sessionMapper,
                          AccessGrantMapper accessGrantMapper, OutboxWriter outboxWriter,
                          IdGenerator idGenerator, TenantCtxProvider tenantCtxProvider) {
        this.nodeMapper = nodeMapper;
        this.pathMapper = pathMapper;
        this.lifecycleLogMapper = lifecycleLogMapper;
        this.userOrgMapper = userOrgMapper;
        this.userRoleMapper = userRoleMapper;
        this.sessionMapper = sessionMapper;
        this.accessGrantMapper = accessGrantMapper;
        this.outboxWriter = outboxWriter;
        this.idGenerator = idGenerator;
        this.tenantCtxProvider = tenantCtxProvider;
    }

    @Override
    public Optional<OrgNodeDTO> get(long nodeId) {
        return Optional.ofNullable(load(nodeId)).map(this::toDto);
    }

    @Override
    public OrgTreeDTO tree(Long rootId, int depth) {
        int bounded = Math.max(1, Math.min(6, depth));
        OrgNode root;
        if (rootId != null) {
            root = load(rootId);
        } else {
            root = new OrgNode();
            root.setId(null);
            root.setName("root");
        }
        return buildTree(root, bounded, rootId != null);
    }

    @Override
    public List<OrgNodeDTO> children(long nodeId) {
        requireNode(nodeId);
        return listChildren(nodeId).stream().map(this::toDto).toList();
    }

    @Override
    public List<OrgNodeDTO> descendants(long nodeId) {
        return subtreeIds(nodeId).stream().filter(id -> id != nodeId)
                .map(nodeMapper::selectById).filter(n -> n != null && !Boolean.TRUE.equals(n.getDeleted()))
                .sorted(Comparator.comparing(OrgNode::getPath, Comparator.nullsLast(String::compareTo)))
                .map(this::toDto).toList();
    }

    @Override
    public List<Long> subtreeIds(long nodeId) {
        requireNode(nodeId);
        List<OrgNodePath> rows = pathMapper.selectList(new LambdaQueryWrapper<OrgNodePath>()
                .eq(OrgNodePath::getAncestorId, nodeId).orderByAsc(OrgNodePath::getDepth));
        return rows.stream().map(OrgNodePath::getDescendantId).toList();
    }

    @Override
    public String pathOf(long nodeId) {
        return requireNode(nodeId).getPath();
    }

    @Override
    public PageResult<OrgNodeDTO> getPage(OrgQuery query) {
        int pn = query.pageNum() < 1 ? 1 : query.pageNum();
        int ps = Math.max(1, Math.min(200, query.pageSize() <= 0 ? 20 : query.pageSize()));
        LambdaQueryWrapper<OrgNode> wrapper = new LambdaQueryWrapper<OrgNode>().eq(OrgNode::getDeleted, false);
        if (hasText(query.keyword())) {
            wrapper.and(w -> w.like(OrgNode::getName, query.keyword()).or().like(OrgNode::getCode, query.keyword()));
        }
        if (hasText(query.nodeType())) {
            wrapper.eq(OrgNode::getNodeType, query.nodeType());
        }
        if (hasText(query.lifecycle())) {
            wrapper.eq(OrgNode::getLifecycle, query.lifecycle());
        }
        if (query.parentId() != null) {
            wrapper.eq(OrgNode::getParentId, query.parentId());
        }
        applyOrgOrder(wrapper, query.orderBy());
        IPage<OrgNode> page = nodeMapper.selectPage(new Page<>(pn, ps), wrapper);
        return PageResult.from(pn, ps, page.getTotal(), page.getRecords().stream().map(this::toDto).toList());
    }

    @Override
    @Transactional
    public long add(OrgSaveCmd cmd) {
        ensureCodeFree(cmd.code(), null);
        OrgNode parent = cmd.parentId() == null ? null : requireNode(cmd.parentId());
        if (parent != null && Set.of("DEREGISTERED", "ARCHIVED").contains(parent.getLifecycle())) {
            throw new BusinessException(IamErrorCode.ORG_STATE_NOT_ALLOWED);
        }
        int level = parent == null ? 0 : parent.getLevel() + 1;
        if (level > MAX_DEPTH) {
            throw new BusinessException(IamErrorCode.ORG_DEPTH_EXCEEDED);
        }
        long id = idGenerator.nextId();
        Instant now = Instant.now();
        OrgNode node = new OrgNode();
        node.setId(id);
        node.setCode(cmd.code());
        node.setName(cmd.name());
        node.setShortName(cmd.shortName());
        node.setNodeType(cmd.nodeType());
        node.setParentId(cmd.parentId());
        node.setPath(parent == null ? "/" + id + "/" : parent.getPath() + id + "/");
        node.setLevel(level);
        node.setSortOrder(cmd.sortOrder() == null ? 0 : cmd.sortOrder());
        node.setLifecycle("PREPARING");
        node.setManagerUserId(cmd.managerUserId());
        node.setDescription(cmd.description());
        node.setCreatedAt(now);
        node.setCreatedBy(operatorId());
        node.setUpdatedAt(now);
        node.setUpdatedBy(operatorId());
        node.setVersion(0);
        node.setDeleted(false);
        nodeMapper.insert(node);
        insertPath(id, id, 0);
        if (parent != null) {
            List<OrgNodePath> ancestors = pathMapper.selectList(new LambdaQueryWrapper<OrgNodePath>()
                    .eq(OrgNodePath::getDescendantId, parent.getId()));
            for (OrgNodePath ancestor : ancestors) {
                insertPath(ancestor.getAncestorId(), id, ancestor.getDepth() + 1);
            }
        }
        publish("OrgChangedEvent", "ORG", String.valueOf(id), orgEventJson(id, "CREATED",
                cmd.parentId(), null, node.getPath()));
        return id;
    }

    @Override
    @Transactional
    public void up(OrgSaveCmd cmd) {
        if (cmd.id() == null) {
            throw new BusinessException(IamErrorCode.ORG_NOT_FOUND);
        }
        OrgNode node = requireNode(cmd.id());
        if (Set.of("ARCHIVED").contains(node.getLifecycle())) {
            throw new BusinessException(IamErrorCode.ORG_STATE_NOT_ALLOWED);
        }
        ensureCodeFree(cmd.code(), cmd.id());
        LambdaUpdateWrapper<OrgNode> update = new LambdaUpdateWrapper<OrgNode>()
                .eq(OrgNode::getId, cmd.id())
                .set(OrgNode::getCode, cmd.code())
                .set(OrgNode::getName, cmd.name())
                .set(OrgNode::getShortName, cmd.shortName())
                .set(OrgNode::getNodeType, cmd.nodeType())
                .set(OrgNode::getManagerUserId, cmd.managerUserId())
                .set(OrgNode::getSortOrder, cmd.sortOrder() == null ? node.getSortOrder() : cmd.sortOrder())
                .set(OrgNode::getDescription, cmd.description())
                .set(OrgNode::getUpdatedAt, Instant.now())
                .set(OrgNode::getUpdatedBy, operatorId());
        nodeMapper.update(null, update);
        publish("OrgChangedEvent", "ORG", String.valueOf(cmd.id()),
                orgEventJson(cmd.id(), "UPDATED", node.getParentId(), node.getPath(), node.getPath()));
    }

    @Override
    @Transactional
    public void move(OrgMoveCmd cmd) {
        OrgNode node = requireNode(cmd.nodeId());
        if (Set.of("DEREGISTERED", "ARCHIVED").contains(node.getLifecycle())) {
            throw new BusinessException(IamErrorCode.ORG_STATE_NOT_ALLOWED);
        }
        OrgNode newParent = requireNode(cmd.newParentId());
        if (Set.of("DEREGISTERED", "ARCHIVED").contains(newParent.getLifecycle())) {
            throw new BusinessException(IamErrorCode.ORG_STATE_NOT_ALLOWED);
        }
        if (cmd.newParentId().equals(node.getId()) || newParent.getPath().startsWith(node.getPath())) {
            throw new BusinessException(IamErrorCode.ORG_TREE_CYCLE);
        }
        List<OrgNodePath> subtree = pathMapper.selectList(new LambdaQueryWrapper<OrgNodePath>()
                .eq(OrgNodePath::getAncestorId, node.getId()));
        if (subtree.size() > MAX_SUBTREE_MOVE) {
            throw new BusinessException(IamErrorCode.ORG_MOVE_TOO_LARGE);
        }
        List<OrgNodePath> newAncestors = pathMapper.selectList(new LambdaQueryWrapper<OrgNodePath>()
                .eq(OrgNodePath::getDescendantId, newParent.getId()));
        int maxSubDepth = subtree.stream().mapToInt(p -> p.getDepth() == null ? 0 : p.getDepth()).max().orElse(0);
        int newBaseLevel = newParent.getLevel() + 1;
        if (newBaseLevel + maxSubDepth > MAX_DEPTH) {
            throw new BusinessException(IamErrorCode.ORG_DEPTH_EXCEEDED);
        }
        String oldPath = node.getPath();
        String newPath = newParent.getPath() + node.getId() + "/";
        int delta = newBaseLevel - node.getLevel();
        Set<Long> subtreeIds = new HashSet<>();
        for (OrgNodePath row : subtree) {
            subtreeIds.add(row.getDescendantId());
            OrgNode descendant = nodeMapper.selectById(row.getDescendantId());
            if (descendant != null) {
                String replaced = descendant.getPath().startsWith(oldPath)
                        ? newPath + descendant.getPath().substring(oldPath.length())
                        : newPath;
                LambdaUpdateWrapper<OrgNode> update = new LambdaUpdateWrapper<OrgNode>()
                        .eq(OrgNode::getId, descendant.getId())
                        .set(OrgNode::getPath, replaced)
                        .set(OrgNode::getLevel, descendant.getLevel() + delta)
                        .set(OrgNode::getUpdatedAt, Instant.now())
                        .set(OrgNode::getUpdatedBy, operatorId());
                if (descendant.getId().equals(node.getId())) {
                    update.set(OrgNode::getParentId, cmd.newParentId());
                    if (cmd.sortOrder() != null) {
                        update.set(OrgNode::getSortOrder, cmd.sortOrder());
                    }
                }
                nodeMapper.update(null, update);
            }
        }
        pathMapper.delete(new LambdaQueryWrapper<OrgNodePath>()
                .in(OrgNodePath::getDescendantId, subtreeIds)
                .notIn(OrgNodePath::getAncestorId, subtreeIds));
        for (OrgNodePath ancestor : newAncestors) {
            for (OrgNodePath sub : subtree) {
                insertPath(ancestor.getAncestorId(), sub.getDescendantId(), ancestor.getDepth() + 1 + sub.getDepth());
            }
        }
        publish("OrgChangedEvent", "ORG", String.valueOf(node.getId()),
                orgEventJson(node.getId(), "MOVED", cmd.newParentId(), oldPath, newPath));
    }

    @Override
    @Transactional
    public void del(long nodeId) {
        OrgNode node = requireNode(nodeId);
        if ("ACTIVE".equals(node.getLifecycle())) {
            throw new BusinessException(IamErrorCode.ORG_STATE_NOT_ALLOWED);
        }
        if (!listChildren(nodeId).isEmpty()) {
            throw new BusinessException(IamErrorCode.ORG_HAS_CHILDREN);
        }
        if (countActiveMembers(nodeId) > 0) {
            throw new BusinessException(IamErrorCode.ORG_HAS_ACTIVE_MEMBERS);
        }
        LambdaUpdateWrapper<OrgNode> update = new LambdaUpdateWrapper<OrgNode>()
                .eq(OrgNode::getId, nodeId)
                .set(OrgNode::getDeleted, true)
                .set(OrgNode::getUpdatedAt, Instant.now())
                .set(OrgNode::getUpdatedBy, operatorId());
        nodeMapper.update(null, update);
        pathMapper.delete(new LambdaQueryWrapper<OrgNodePath>().eq(OrgNodePath::getDescendantId, nodeId));
        publish("OrgChangedEvent", "ORG", String.valueOf(nodeId),
                orgEventJson(nodeId, "DELETED", node.getParentId(), node.getPath(), null));
    }

    @Override
    @Transactional
    public OrgLifecycleDTO transition(long nodeId, String targetState, String reason) {
        OrgNode node = requireNode(nodeId);
        String from = node.getLifecycle();
        if (from.equals(targetState)) {
            return new OrgLifecycleDTO(nodeId, from, targetState, Instant.now(), reason, 0, null);
        }
        int affected = 0;
        boolean allowed = switch (from) {
            case "PREPARING" -> "ACTIVE".equals(targetState) || "DEREGISTERED".equals(targetState);
            case "ACTIVE" -> "DEREGISTERED".equals(targetState);
            case "DEREGISTERED" -> "ACTIVE".equals(targetState) || "ARCHIVED".equals(targetState);
            default -> false;
        };
        if (!allowed) {
            throw new BusinessException(IamErrorCode.ORG_STATE_NOT_ALLOWED);
        }
        if ("ACTIVE".equals(targetState) && "PREPARING".equals(from)) {
            if (node.getParentId() != null) {
                OrgNode parent = requireNode(node.getParentId());
                if (!"ACTIVE".equals(parent.getLifecycle())) {
                    throw new BusinessException(IamErrorCode.ORG_STATE_NOT_ALLOWED);
                }
            }
        }
        if ("ACTIVE".equals(targetState) && "DEREGISTERED".equals(from)) {
            if (!isSuperAdmin()) {
                throw new BusinessException(IamErrorCode.ORG_STATE_NOT_ALLOWED);
            }
            checkAncestorsActive(node);
        }
        if ("DEREGISTERED".equals(targetState)) {
            boolean activeChild = listChildren(nodeId).stream().anyMatch(c -> "ACTIVE".equals(c.getLifecycle()));
            if (activeChild) {
                throw new BusinessException(IamErrorCode.ORG_STATE_NOT_ALLOWED);
            }
            affected = countActiveMembers(nodeId);
            if (affected > 0 && !(isSuperAdmin() && hasText(reason))) {
                throw new BusinessException(IamErrorCode.ORG_HAS_ACTIVE_MEMBERS);
            }
        }
        Instant now = Instant.now();
        Long operator = operatorId();
        nodeMapper.update(null, new LambdaUpdateWrapper<OrgNode>()
                .eq(OrgNode::getId, nodeId)
                .set(OrgNode::getLifecycle, targetState)
                .set(OrgNode::getUpdatedAt, now)
                .set(OrgNode::getUpdatedBy, operatorId()));
        if ("DEREGISTERED".equals(targetState)) {
            userOrgMapper.update(null, new LambdaUpdateWrapper<UserOrg>()
                    .eq(UserOrg::getOrgId, nodeId).eq(UserOrg::getStatus, "ACTIVE").eq(UserOrg::getDeleted, false)
                    .set(UserOrg::getStatus, "SUSPENDED").set(UserOrg::getUpdatedAt, now));
            userRoleMapper.update(null, new LambdaUpdateWrapper<UserRole>()
                    .eq(UserRole::getOrgScopeId, nodeId).eq(UserRole::getStatus, "ACTIVE")
                    .eq(UserRole::getDeleted, false)
                    .set(UserRole::getStatus, "REVOKED").set(UserRole::getUpdatedAt, now));
            sessionMapper.update(null, new LambdaUpdateWrapper<AuthSession>()
                    .eq(AuthSession::getOrgId, nodeId).eq(AuthSession::getStatus, "ACTIVE")
                    .set(AuthSession::getStatus, "REVOKED").set(AuthSession::getRevokedReason, "ORG_DEREGISTERED")
                    .set(AuthSession::getUpdatedAt, now));
            accessGrantMapper.update(null, new LambdaUpdateWrapper<AccessGrant>()
                    .eq(AccessGrant::getStatus, "ACTIVE").eq(AccessGrant::getDeleted, false)
                    .set(AccessGrant::getStatus, "REVOKED").set(AccessGrant::getUpdatedAt, now));
        }
        OrgLifecycleLog log = new OrgLifecycleLog();
        log.setId(idGenerator.nextId());
        log.setNodeId(nodeId);
        log.setFromState(from);
        log.setToState(targetState);
        log.setReason(reason);
        log.setAffectedUserCount(affected);
        log.setHandoverToOrgId(null);
        log.setOperatorId(operator);
        log.setCreatedAt(now);
        lifecycleLogMapper.insert(log);
        String eventId = UUID.randomUUID().toString();
        OrgLifecycleChangedEvent lifecycleEvent = new OrgLifecycleChangedEvent(eventId, now, nodeId, from,
                targetState, reason, affected, null, operator);
        Long orgId = tenantCtxProvider.currentOrgId().orElse(null);
        outboxWriter.publish(eventId, "OrgLifecycleChangedEvent", "ORG", String.valueOf(nodeId),
                JsonUtils.toJson(lifecycleEvent), orgId, operator);
        return new OrgLifecycleDTO(nodeId, from, targetState, now, reason, affected, null);
    }

    @Override
    public OrgDeregisterPreviewDTO deregisterPreview(long nodeId) {
        requireNode(nodeId);
        List<OrgNodeDTO> descendants = descendants(nodeId);
        int userCount = countActiveMembers(nodeId);
        Long activeRoleCount = userRoleMapper.selectCount(new LambdaQueryWrapper<UserRole>()
                .eq(UserRole::getOrgScopeId, nodeId).eq(UserRole::getStatus, "ACTIVE")
                .eq(UserRole::getDeleted, false));
        Long onlineSessions = sessionMapper.selectCount(new LambdaQueryWrapper<AuthSession>()
                .eq(AuthSession::getOrgId, nodeId).eq(AuthSession::getStatus, "ACTIVE"));
        Long grants = accessGrantMapper.selectCount(new LambdaQueryWrapper<AccessGrant>()
                .eq(AccessGrant::getStatus, "ACTIVE").eq(AccessGrant::getDeleted, false));
        List<String> blockers = new ArrayList<>();
        boolean hasActiveChild = listChildren(nodeId).stream().anyMatch(c -> "ACTIVE".equals(c.getLifecycle()));
        if (hasActiveChild) {
            blockers.add("存在运营中的下级组织");
        }
        if (userCount > 0) {
            blockers.add("仍有 " + userCount + " 名在职成员");
        }
        return new OrgDeregisterPreviewDTO(nodeId, descendants.size(), userCount,
                activeRoleCount == null ? 0 : activeRoleCount.intValue(),
                onlineSessions == null ? 0 : onlineSessions.intValue(),
                grants == null ? 0 : grants.intValue(), blockers);
    }

    private OrgTreeDTO buildTree(OrgNode node, int remaining, boolean includeNode) {
        List<OrgTreeDTO> childTrees = new ArrayList<>();
        if (remaining > 0 && node.getId() != null) {
            for (OrgNode child : listChildren(node.getId())) {
                childTrees.add(buildTree(child, remaining - 1, true));
            }
        }
        if (includeNode) {
            return new OrgTreeDTO(toDto(node), childTrees);
        }
        List<OrgTreeDTO> roots = new ArrayList<>();
        for (OrgNode root : nodeMapper.selectList(new LambdaQueryWrapper<OrgNode>()
                .isNull(OrgNode::getParentId).eq(OrgNode::getDeleted, false)
                .orderByAsc(OrgNode::getSortOrder, OrgNode::getId))) {
            roots.add(buildTree(root, remaining - 1, true));
        }
        return roots.isEmpty() ? new OrgTreeDTO(null, List.of()) : roots.getFirst();
    }

    private List<OrgNode> listChildren(long nodeId) {
        return nodeMapper.selectList(new LambdaQueryWrapper<OrgNode>()
                .eq(OrgNode::getParentId, nodeId).eq(OrgNode::getDeleted, false)
                .orderByAsc(OrgNode::getSortOrder, OrgNode::getId));
    }

    private OrgNode requireNode(long nodeId) {
        OrgNode node = nodeMapper.selectById(nodeId);
        if (node == null || Boolean.TRUE.equals(node.getDeleted())) {
            throw new BusinessException(IamErrorCode.ORG_NOT_FOUND);
        }
        return node;
    }

    private OrgNode load(long nodeId) {
        OrgNode node = nodeMapper.selectById(nodeId);
        return node == null || Boolean.TRUE.equals(node.getDeleted()) ? null : node;
    }

    private void ensureCodeFree(String code, Long excludeId) {
        LambdaQueryWrapper<OrgNode> wrapper = new LambdaQueryWrapper<OrgNode>()
                .eq(OrgNode::getCode, code).eq(OrgNode::getDeleted, false);
        if (excludeId != null) {
            wrapper.ne(OrgNode::getId, excludeId);
        }
        Long count = nodeMapper.selectCount(wrapper);
        if (count != null && count > 0) {
            throw new BusinessException(IamErrorCode.ORG_CODE_DUPLICATED);
        }
    }

    private int countActiveMembers(long nodeId) {
        Long count = userOrgMapper.selectCount(new LambdaQueryWrapper<UserOrg>()
                .eq(UserOrg::getOrgId, nodeId).eq(UserOrg::getStatus, "ACTIVE").eq(UserOrg::getDeleted, false));
        return count == null ? 0 : count.intValue();
    }

    private void insertPath(long ancestorId, long descendantId, int depth) {
        OrgNodePath path = new OrgNodePath();
        path.setAncestorId(ancestorId);
        path.setDescendantId(descendantId);
        path.setDepth(depth);
        pathMapper.insert(path);
    }

    private void checkAncestorsActive(OrgNode node) {
        List<OrgNodePath> ancestors = pathMapper.selectList(new LambdaQueryWrapper<OrgNodePath>()
                .eq(OrgNodePath::getDescendantId, node.getId()).gt(OrgNodePath::getDepth, 0));
        for (OrgNodePath ancestor : ancestors) {
            OrgNode a = nodeMapper.selectById(ancestor.getAncestorId());
            if (a != null && !"ACTIVE".equals(a.getLifecycle())) {
                throw new BusinessException(IamErrorCode.ORG_STATE_NOT_ALLOWED);
            }
        }
    }

    private boolean isSuperAdmin() {
        return tenantCtxProvider.current().map(TenantContext::superAdmin).orElse(false);
    }

    private Long operatorId() {
        return tenantCtxProvider.current().map(TenantContext::userId).orElse(0L);
    }

    private void publish(String type, String aggregateType, String aggregateId, String payload) {
        Long orgId = tenantCtxProvider.currentOrgId().orElse(null);
        outboxWriter.publish(type, aggregateType, aggregateId, payload, orgId, operatorId());
    }

    private String orgEventJson(long id, String changeType, Long parentId, String oldPath, String newPath) {
        return "{\"nodeId\":" + id + ",\"changeType\":" + OutboxWriter.quote(changeType)
                + ",\"parentId\":" + (parentId == null ? "null" : parentId)
                + ",\"oldPath\":" + OutboxWriter.quote(oldPath)
                + ",\"newPath\":" + OutboxWriter.quote(newPath) + "}";
    }

    private OrgNodeDTO toDto(OrgNode node) {
        return new OrgNodeDTO(node.getId(), node.getCode(), node.getName(), node.getShortName(),
                node.getNodeType(), node.getParentId(), node.getPath(),
                node.getLevel() == null ? 0 : node.getLevel(), node.getLifecycle(),
                node.getManagerUserId(), node.getSortOrder() == null ? 0 : node.getSortOrder());
    }

    private void applyOrgOrder(LambdaQueryWrapper<OrgNode> wrapper, String orderBy) {
        String col = orderBy == null ? "" : orderBy;
        switch (col) {
            case "code" -> wrapper.orderByAsc(OrgNode::getCode);
            case "name" -> wrapper.orderByAsc(OrgNode::getName);
            case "level" -> wrapper.orderByAsc(OrgNode::getLevel);
            case "createdAt" -> wrapper.orderByDesc(OrgNode::getCreatedAt);
            default -> wrapper.orderByAsc(OrgNode::getSortOrder, OrgNode::getId);
        }
    }

    private static boolean hasText(String value) {
        return value != null && !value.isBlank();
    }
}
