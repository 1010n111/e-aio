package com.eaio.workflow.application.instance;

import java.util.ArrayList;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;

import com.eaio.common.exception.BusinessException;
import com.eaio.common.json.JsonUtils;
import com.eaio.iam.api.DirectoryApi;
import com.eaio.iam.api.OrgApi;
import com.eaio.iam.api.SoDCheckApi;
import com.eaio.iam.api.UserApi;
import com.eaio.iam.api.dto.OrgNodeDTO;
import com.eaio.iam.api.dto.SoDCheckResultDTO;
import com.eaio.workflow.api.WorkflowErrorCode;
import com.eaio.workflow.domain.definition.ProcessNode;
import com.eaio.workflow.domain.instance.ProcessInstance;
import org.springframework.beans.factory.ObjectProvider;
import org.springframework.boot.autoconfigure.condition.ConditionalOnProperty;
import org.springframework.stereotype.Component;

@Component
@ConditionalOnProperty(name = "spring.datasource.url")
public class AssigneeResolver {

    private static final String STATUS_ACTIVE = "ACTIVE";

    private final ObjectProvider<UserApi> userApiProvider;
    private final ObjectProvider<OrgApi> orgApiProvider;
    private final ObjectProvider<DirectoryApi> directoryApiProvider;
    private final ObjectProvider<SoDCheckApi> sodCheckApiProvider;

    public AssigneeResolver(ObjectProvider<UserApi> userApiProvider, ObjectProvider<OrgApi> orgApiProvider,
            ObjectProvider<DirectoryApi> directoryApiProvider, ObjectProvider<SoDCheckApi> sodCheckApiProvider) {
        this.userApiProvider = userApiProvider;
        this.orgApiProvider = orgApiProvider;
        this.directoryApiProvider = directoryApiProvider;
        this.sodCheckApiProvider = sodCheckApiProvider;
    }

    public List<Long> resolve(ProcessInstance instance, ProcessNode node) {
        return resolveDetailed(instance, node).assigned();
    }

    public record Resolution(String assigneeType, List<Long> candidates, List<Long> excluded) {
        public List<Long> assigned() {
            List<Long> result = new ArrayList<>(candidates);
            result.removeAll(excluded);
            return result;
        }
    }

    public Resolution resolveDetailed(ProcessInstance instance, ProcessNode node) {
        if (node == null) {
            throw new BusinessException(WorkflowErrorCode.WF_NO_ELIGIBLE_APPROVER,
                    "节点定义缺失，无法解析审批人");
        }
        String type = node.getAssigneeType();
        Map<String, Object> config = parseConfig(node.getAssigneeConfig());
        List<Long> candidates = switch (type == null ? "" : type) {
            case "INITIATOR" -> List.of(instance.getInitiatorId());
            case "ORG_MANAGER" -> resolveOrgManager(instance, config);
            case "USER" -> resolveUsers(config);
            case "ROLE" -> resolveRole(instance, config);
            case "POSITION_LEVEL" -> resolvePositionLevel(instance, config);
            default -> throw new BusinessException(WorkflowErrorCode.WF_NO_ELIGIBLE_APPROVER,
                    "未知的审批人类型: " + type);
        };
        List<Long> eligible = filterActive(candidates);
        if (eligible.isEmpty()) {
            throw new BusinessException(WorkflowErrorCode.WF_NO_ELIGIBLE_APPROVER,
                    "节点 " + node.getNodeKey() + " 无可选审批人");
        }
        String sodCode = node.getSodPermissionCode();
        if (sodCode == null || sodCode.isBlank()) {
            return new Resolution(type, eligible, List.of());
        }
        SoDCheckApi sodCheckApi = sodCheckApiProvider.getIfAvailable();
        if (sodCheckApi == null) {
            return new Resolution(type, eligible, List.of());
        }
        List<Long> allowed = new ArrayList<>();
        List<Long> excluded = new ArrayList<>();
        for (Long userId : eligible) {
            SoDCheckResultDTO result = sodCheckApi.check(userId, List.of(sodCode.trim()));
            if (result != null && result.passed()) {
                allowed.add(userId);
            } else {
                excluded.add(userId);
            }
        }
        if (allowed.isEmpty()) {
            throw new BusinessException(WorkflowErrorCode.WF_SOD_CONFLICT,
                    "节点 " + node.getNodeKey() + " 因 SoD 冲突无可选审批人，已排除 " + excluded.size() + " 人");
        }
        return new Resolution(type, eligible, excluded);
    }

    private List<Long> resolveOrgManager(ProcessInstance instance, Map<String, Object> config) {
        int levelsUp = intValue(config.get("levelsUp"), 1);
        if (levelsUp < 1 || levelsUp > 6) {
            levelsUp = 1;
        }
        OrgApi orgApi = orgApiProvider.getIfAvailable();
        if (orgApi == null) {
            throw new BusinessException(WorkflowErrorCode.WF_NO_ELIGIBLE_APPROVER, "组织服务不可用");
        }
        OrgNodeDTO current = orgApi.get(instance.getOrgId()).orElse(null);
        for (int i = 1; i < levelsUp && current != null; i++) {
            current = current.parentId() == null ? null : orgApi.get(current.parentId()).orElse(null);
        }
        while (current != null) {
            Long managerId = current.managerUserId();
            if (managerId != null && isActive(managerId)) {
                return List.of(managerId);
            }
            current = current.parentId() == null ? null : orgApi.get(current.parentId()).orElse(null);
        }
        return List.of();
    }

    private List<Long> resolveUsers(Map<String, Object> config) {
        Object raw = config.get("userIds");
        if (!(raw instanceof List<?> list)) {
            throw new BusinessException(WorkflowErrorCode.WF_NO_ELIGIBLE_APPROVER,
                    "USER 类型缺少 userIds");
        }
        List<Long> ids = new ArrayList<>();
        for (Object item : list) {
            Long id = longValue(item);
            if (id != null) {
                ids.add(id);
            }
        }
        return ids;
    }

    private List<Long> resolveRole(ProcessInstance instance, Map<String, Object> config) {
        String roleCode = stringValue(config.get("roleCode"));
        if (roleCode == null || roleCode.isBlank()) {
            throw new BusinessException(WorkflowErrorCode.WF_NO_ELIGIBLE_APPROVER,
                    "ROLE 类型缺少 roleCode");
        }
        DirectoryApi directoryApi = directoryApiProvider.getIfAvailable();
        if (directoryApi == null) {
            throw new BusinessException(WorkflowErrorCode.WF_NO_ELIGIBLE_APPROVER, "目录服务不可用");
        }
        OrgScope scope = resolveScope(instance, config);
        List<Long> ids = directoryApi.listUserIdsByRole(roleCode.trim(), scope.orgId(), scope.includeChildren());
        return ids == null ? List.of() : ids;
    }

    private List<Long> resolvePositionLevel(ProcessInstance instance, Map<String, Object> config) {
        Object raw = config.get("minLevel");
        if (raw == null) {
            throw new BusinessException(WorkflowErrorCode.WF_NO_ELIGIBLE_APPROVER,
                    "POSITION_LEVEL 类型缺少 minLevel");
        }
        short minLevel = (short) intValue(raw, 1);
        DirectoryApi directoryApi = directoryApiProvider.getIfAvailable();
        if (directoryApi == null) {
            throw new BusinessException(WorkflowErrorCode.WF_NO_ELIGIBLE_APPROVER, "目录服务不可用");
        }
        OrgScope scope = resolveScope(instance, config);
        List<Long> ids = directoryApi.listUserIdsByPositionLevel(scope.orgId(), scope.includeChildren(), minLevel);
        return ids == null ? List.of() : ids;
    }

    private OrgScope resolveScope(ProcessInstance instance, Map<String, Object> config) {
        String orgScope = stringValue(config.get("orgScope"));
        if (orgScope == null || orgScope.isBlank()) {
            orgScope = "ORG";
        }
        return switch (orgScope) {
            case "ORG_SUBTREE" -> new OrgScope(instance.getOrgId(), true);
            case "GROUP" -> new OrgScope(rootOrgId(instance.getOrgId()), true);
            default -> new OrgScope(instance.getOrgId(), false);
        };
    }

    private long rootOrgId(Long orgId) {
        OrgApi orgApi = orgApiProvider.getIfAvailable();
        if (orgApi == null || orgId == null) {
            return orgId == null ? 0L : orgId;
        }
        OrgNodeDTO current = orgApi.get(orgId).orElse(null);
        while (current != null && current.parentId() != null) {
            OrgNodeDTO parent = orgApi.get(current.parentId()).orElse(null);
            if (parent == null) {
                break;
            }
            current = parent;
        }
        return current == null ? orgId : current.id();
    }

    private List<Long> filterActive(List<Long> candidates) {
        UserApi userApi = userApiProvider.getIfAvailable();
        Set<Long> active = new LinkedHashSet<>();
        for (Long id : candidates) {
            if (id == null) {
                continue;
            }
            if (userApi == null) {
                active.add(id);
                continue;
            }
            var user = userApi.get(id).orElse(null);
            if (user != null && STATUS_ACTIVE.equals(user.status())) {
                active.add(id);
            }
        }
        return new ArrayList<>(active);
    }

    private boolean isActive(Long userId) {
        UserApi userApi = userApiProvider.getIfAvailable();
        if (userApi == null) {
            return true;
        }
        var user = userApi.get(userId).orElse(null);
        return user != null && STATUS_ACTIVE.equals(user.status());
    }

    private Map<String, Object> parseConfig(String json) {
        if (json == null || json.isBlank()) {
            return Map.of();
        }
        return JsonUtils.toMap(json);
    }

    private static int intValue(Object value, int fallback) {
        if (value instanceof Number number) {
            return number.intValue();
        }
        if (value instanceof String text) {
            try {
                return Integer.parseInt(text.trim());
            } catch (NumberFormatException ignored) {
                return fallback;
            }
        }
        return fallback;
    }

    private static Long longValue(Object value) {
        if (value instanceof Number number) {
            return number.longValue();
        }
        if (value instanceof String text) {
            try {
                return Long.parseLong(text.trim());
            } catch (NumberFormatException ignored) {
                return null;
            }
        }
        return null;
    }

    private static String stringValue(Object value) {
        return value == null ? null : String.valueOf(value);
    }

    private record OrgScope(long orgId, boolean includeChildren) {
    }
}
