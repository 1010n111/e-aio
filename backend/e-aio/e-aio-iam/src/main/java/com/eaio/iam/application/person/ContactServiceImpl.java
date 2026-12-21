package com.eaio.iam.application.person;

import com.baomidou.mybatisplus.core.conditions.query.LambdaQueryWrapper;
import com.eaio.common.api.PageResult;
import com.eaio.common.exception.BusinessException;
import com.eaio.iam.api.IamErrorCode;
import com.eaio.iam.api.PermissionApi;
import com.eaio.iam.api.dto.ContactDTO;
import com.eaio.iam.api.dto.ContactQuery;
import com.eaio.iam.api.dto.DataScopeDTO;
import com.eaio.iam.api.dto.TenantContext;
import com.eaio.iam.application.context.TenantContextHolder;
import com.eaio.iam.infrastructure.persistence.entity.Employee;
import com.eaio.iam.infrastructure.persistence.entity.OrgNode;
import com.eaio.iam.infrastructure.persistence.entity.Position;
import com.eaio.iam.infrastructure.persistence.entity.SysUser;
import com.eaio.iam.infrastructure.persistence.entity.UserOrg;
import com.eaio.iam.infrastructure.persistence.mapper.EmployeeMapper;
import com.eaio.iam.infrastructure.persistence.mapper.OrgNodeMapper;
import com.eaio.iam.infrastructure.persistence.mapper.PositionMapper;
import com.eaio.iam.infrastructure.persistence.mapper.SysUserMapper;
import com.eaio.iam.infrastructure.persistence.mapper.UserOrgMapper;
import org.springframework.boot.autoconfigure.condition.ConditionalOnProperty;
import org.springframework.stereotype.Service;

import java.util.ArrayList;
import java.util.Comparator;
import java.util.HashMap;
import java.util.HashSet;
import java.util.List;
import java.util.Map;
import java.util.Objects;
import java.util.Set;
import java.util.stream.Collectors;

@Service
@ConditionalOnProperty(name = "spring.datasource.url")
public class ContactServiceImpl {

    private final SysUserMapper userMapper;
    private final UserOrgMapper userOrgMapper;
    private final OrgNodeMapper orgNodeMapper;
    private final EmployeeMapper employeeMapper;
    private final PositionMapper positionMapper;
    private final PermissionApi permissionApi;

    public ContactServiceImpl(SysUserMapper userMapper, UserOrgMapper userOrgMapper,
                              OrgNodeMapper orgNodeMapper, EmployeeMapper employeeMapper,
                              PositionMapper positionMapper, PermissionApi permissionApi) {
        this.userMapper = userMapper;
        this.userOrgMapper = userOrgMapper;
        this.orgNodeMapper = orgNodeMapper;
        this.employeeMapper = employeeMapper;
        this.positionMapper = positionMapper;
        this.permissionApi = permissionApi;
    }

    public PageResult<ContactDTO> getPage(ContactQuery query) {
        int pageNum = Math.max(1, query == null ? 1 : query.pageNum());
        int pageSize = Math.min(200, Math.max(1, query == null ? 20 : query.pageSize()));
        TenantContext context = TenantContextHolder.get();
        if (context == null) {
            throw new BusinessException(IamErrorCode.TENANT_CONTEXT_MISSING);
        }
        DataScopeDTO scope = permissionApi.resolveDataScope(context.userId(), "iam:contact", context.orgId());
        if (scope == null || scope.deny()) {
            return PageResult.from(pageNum, pageSize, 0L, List.of());
        }
        boolean all = "ALL".equals(scope.scopeType());
        Set<Long> allowedOrgs = scope.orgIds() == null ? Set.of() : new HashSet<>(scope.orgIds());
        Long ownerId = scope.ownerId();
        if (!all && allowedOrgs.isEmpty() && ownerId == null) {
            return PageResult.from(pageNum, pageSize, 0L, List.of());
        }
        Set<Long> queryOrgIds = null;
        if (query != null && query.orgId() != null) {
            queryOrgIds = new HashSet<>();
            queryOrgIds.add(query.orgId());
            if (Boolean.TRUE.equals(query.includeSubOrg())) {
                OrgNode node = orgNodeMapper.selectById(query.orgId());
                if (node != null && !Boolean.TRUE.equals(node.getDeleted()) && node.getPath() != null) {
                    for (OrgNode child : orgNodeMapper.selectList(new LambdaQueryWrapper<OrgNode>()
                            .likeRight(OrgNode::getPath, node.getPath()).eq(OrgNode::getDeleted, false))) {
                        queryOrgIds.add(child.getId());
                    }
                }
            }
            if (!all && !allowedOrgs.isEmpty()) {
                queryOrgIds.retainAll(allowedOrgs);
            }
            if (queryOrgIds.isEmpty()) {
                return PageResult.from(pageNum, pageSize, 0L, List.of());
            }
        }
        Long positionId = null;
        if (query != null && query.positionCode() != null && !query.positionCode().isBlank()) {
            Position position = positionMapper.selectOne(new LambdaQueryWrapper<Position>()
                    .eq(Position::getCode, query.positionCode()).eq(Position::getDeleted, false).last("LIMIT 1"));
            if (position == null) {
                return PageResult.from(pageNum, pageSize, 0L, List.of());
            }
            positionId = position.getId();
        }
        LambdaQueryWrapper<SysUser> userWrapper = new LambdaQueryWrapper<SysUser>()
                .eq(SysUser::getDeleted, false).ne(SysUser::getStatus, "DISABLED");
        if (query != null && query.keyword() != null && !query.keyword().isBlank()) {
            String keyword = query.keyword();
            userWrapper.and(w -> w.like(SysUser::getUsername, keyword)
                    .or().like(SysUser::getNickname, keyword)
                    .or().like(SysUser::getRealName, keyword)
                    .or().like(SysUser::getMobile, keyword)
                    .or().like(SysUser::getEmail, keyword));
        }
        List<SysUser> users = userMapper.selectList(userWrapper);
        if (users.isEmpty()) {
            return PageResult.from(pageNum, pageSize, 0L, List.of());
        }
        List<Long> userIds = users.stream().map(SysUser::getId).toList();
        Map<Long, List<UserOrg>> linksByUser = new HashMap<>();
        for (UserOrg link : userOrgMapper.selectList(new LambdaQueryWrapper<UserOrg>()
                .in(UserOrg::getUserId, userIds).eq(UserOrg::getDeleted, false).eq(UserOrg::getStatus, "ACTIVE"))) {
            linksByUser.computeIfAbsent(link.getUserId(), key -> new ArrayList<>()).add(link);
        }
        List<Row> rows = new ArrayList<>();
        // ponytail: in-memory visibility filter + paging over sys_user; switch to SQL join if contact volume grows large.
        for (SysUser user : users) {
            List<UserOrg> candidates = new ArrayList<>(linksByUser.getOrDefault(user.getId(), List.of()));
            if (queryOrgIds != null) {
                Set<Long> wantedOrgs = queryOrgIds;
                candidates.removeIf(link -> !wantedOrgs.contains(link.getOrgId()));
                if (candidates.isEmpty()) {
                    continue;
                }
            }
            boolean self = ownerId != null && ownerId.equals(user.getId());
            if (!all && allowedOrgs.isEmpty() && !self) {
                continue;
            }
            if (!all && !allowedOrgs.isEmpty()) {
                candidates.removeIf(link -> !allowedOrgs.contains(link.getOrgId()));
            }
            if (!all && candidates.isEmpty() && !self) {
                continue;
            }
            if (positionId != null) {
                Long wantedPosition = positionId;
                candidates.removeIf(link -> !wantedPosition.equals(link.getPositionId()));
                if (candidates.isEmpty()) {
                    continue;
                }
            }
            UserOrg primary = candidates.stream()
                    .min(Comparator.comparing((UserOrg link) -> !Boolean.TRUE.equals(link.getIsPrimary())))
                    .orElse(null);
            rows.add(new Row(user, primary));
        }
        if (rows.isEmpty()) {
            return PageResult.from(pageNum, pageSize, 0L, List.of());
        }
        Set<Long> orgIds = rows.stream().map(row -> row.link() == null ? null : row.link().getOrgId())
                .filter(Objects::nonNull).collect(Collectors.toSet());
        Map<Long, String> orgNames = new HashMap<>();
        if (!orgIds.isEmpty()) {
            for (OrgNode node : orgNodeMapper.selectBatchIds(orgIds)) {
                orgNames.put(node.getId(), node.getName());
            }
        }
        Set<Long> positionIds = rows.stream().map(row -> row.link() == null ? null : row.link().getPositionId())
                .filter(Objects::nonNull).collect(Collectors.toSet());
        Map<Long, String> positionNames = new HashMap<>();
        if (!positionIds.isEmpty()) {
            for (Position position : positionMapper.selectBatchIds(positionIds)) {
                if (!Boolean.TRUE.equals(position.getDeleted())) {
                    positionNames.put(position.getId(), position.getName());
                }
            }
        }
        Set<Long> rowUserIds = rows.stream().map(row -> row.user().getId()).collect(Collectors.toSet());
        Map<Long, String> workPhones = new HashMap<>();
        for (Employee employee : employeeMapper.selectList(new LambdaQueryWrapper<Employee>()
                .in(Employee::getUserId, rowUserIds).eq(Employee::getDeleted, false)
                .orderByDesc(Employee::getHireDate))) {
            workPhones.putIfAbsent(employee.getUserId(), employee.getWorkPhone());
        }
        List<ContactDTO> contacts = new ArrayList<>();
        for (Row row : rows) {
            SysUser user = row.user();
            UserOrg link = row.link();
            Long orgId = link == null ? null : link.getOrgId();
            Long positionIdValue = link == null ? null : link.getPositionId();
            contacts.add(new ContactDTO(user.getId(), user.getUsername(), user.getRealName(),
                    user.getNickname(), user.getMobile(), user.getEmail(), orgId,
                    orgId == null ? null : orgNames.get(orgId),
                    positionIdValue == null ? null : positionNames.get(positionIdValue),
                    workPhones.get(user.getId())));
        }
        String sortKey = "username";
        boolean desc = false;
        if (query != null && query.orderBy() != null && !query.orderBy().isBlank()) {
            String[] parts = query.orderBy().trim().split("\\s+");
            sortKey = parts[0];
            desc = parts.length > 1 && "desc".equalsIgnoreCase(parts[1]);
        }
        Comparator<ContactDTO> comparator = switch (sortKey) {
            case "realName" -> Comparator.comparing((ContactDTO c) -> nullSafe(c.realName()));
            case "orgName" -> Comparator.comparing((ContactDTO c) -> nullSafe(c.orgName()));
            case "userId" -> Comparator.comparing(ContactDTO::userId, Comparator.nullsLast(Long::compareTo));
            default -> Comparator.comparing((ContactDTO c) -> nullSafe(c.username()));
        };
        if (desc) {
            comparator = comparator.reversed();
        }
        comparator = comparator.thenComparing(ContactDTO::userId, Comparator.nullsLast(Long::compareTo));
        contacts.sort(comparator);
        long total = contacts.size();
        int from = (pageNum - 1) * pageSize;
        if (from >= contacts.size()) {
            return PageResult.from(pageNum, pageSize, total, List.of());
        }
        int to = Math.min(contacts.size(), from + pageSize);
        return PageResult.from(pageNum, pageSize, total, contacts.subList(from, to));
    }

    private static String nullSafe(String value) {
        return value == null ? "" : value;
    }

    private record Row(SysUser user, UserOrg link) {
    }
}
