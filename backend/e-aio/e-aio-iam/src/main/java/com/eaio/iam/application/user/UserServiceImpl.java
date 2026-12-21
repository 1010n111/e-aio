package com.eaio.iam.application.user;

import com.baomidou.mybatisplus.core.conditions.query.LambdaQueryWrapper;
import com.baomidou.mybatisplus.core.conditions.update.LambdaUpdateWrapper;
import com.baomidou.mybatisplus.extension.plugins.pagination.Page;
import com.eaio.common.api.PageResult;
import com.eaio.common.exception.BusinessException;
import com.eaio.common.id.IdGenerator;
import com.eaio.iam.api.IamErrorCode;
import com.eaio.iam.api.UserApi;
import com.eaio.iam.api.dto.RoleBriefDTO;
import com.eaio.iam.api.dto.UserBriefDTO;
import com.eaio.iam.api.dto.UserDTO;
import com.eaio.iam.api.dto.UserOrgCmd;
import com.eaio.iam.api.dto.UserOrgDTO;
import com.eaio.iam.api.dto.UserQuery;
import com.eaio.iam.api.dto.UserSaveCmd;
import com.eaio.iam.application.context.TenantContextHolder;
import com.eaio.iam.infrastructure.persistence.entity.AuthRefreshToken;
import com.eaio.iam.infrastructure.persistence.entity.AuthSession;
import com.eaio.iam.infrastructure.persistence.entity.Employee;
import com.eaio.iam.infrastructure.persistence.entity.OrgNode;
import com.eaio.iam.infrastructure.persistence.entity.Role;
import com.eaio.iam.infrastructure.persistence.entity.SysUser;
import com.eaio.iam.infrastructure.persistence.entity.UserOrg;
import com.eaio.iam.infrastructure.persistence.entity.UserRole;
import com.eaio.iam.infrastructure.persistence.mapper.EmployeeMapper;
import com.eaio.iam.infrastructure.persistence.mapper.AuthRefreshTokenMapper;
import com.eaio.iam.infrastructure.persistence.mapper.AuthSessionMapper;
import com.eaio.iam.infrastructure.persistence.mapper.OrgNodeMapper;
import com.eaio.iam.infrastructure.persistence.mapper.RoleMapper;
import com.eaio.iam.infrastructure.persistence.mapper.SysUserMapper;
import com.eaio.iam.infrastructure.persistence.mapper.UserOrgMapper;
import com.eaio.iam.infrastructure.persistence.mapper.UserRoleMapper;
import org.springframework.boot.autoconfigure.condition.ConditionalOnProperty;
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.security.SecureRandom;
import java.time.Instant;
import java.util.ArrayList;
import java.util.Base64;
import java.util.Collection;
import java.util.HashSet;
import java.util.List;
import java.util.Optional;
import java.util.Set;

@Service
@ConditionalOnProperty(name = "spring.datasource.url")
public class UserServiceImpl implements UserApi {

    private static final SecureRandom RANDOM = new SecureRandom();
    private final SysUserMapper userMapper;
    private final UserOrgMapper userOrgMapper;
    private final OrgNodeMapper orgNodeMapper;
    private final UserRoleMapper userRoleMapper;
    private final RoleMapper roleMapper;
    private final EmployeeMapper employeeMapper;
    private final AuthSessionMapper authSessionMapper;
    private final AuthRefreshTokenMapper authRefreshTokenMapper;
    private final PasswordEncoder passwordEncoder;
    private final IdGenerator idGenerator;

    public UserServiceImpl(SysUserMapper userMapper, UserOrgMapper userOrgMapper, OrgNodeMapper orgNodeMapper,
                           UserRoleMapper userRoleMapper, RoleMapper roleMapper, EmployeeMapper employeeMapper,
                           AuthSessionMapper authSessionMapper, AuthRefreshTokenMapper authRefreshTokenMapper,
                           PasswordEncoder passwordEncoder, IdGenerator idGenerator) {
        this.userMapper = userMapper;
        this.userOrgMapper = userOrgMapper;
        this.orgNodeMapper = orgNodeMapper;
        this.userRoleMapper = userRoleMapper;
        this.roleMapper = roleMapper;
        this.employeeMapper = employeeMapper;
        this.authSessionMapper = authSessionMapper;
        this.authRefreshTokenMapper = authRefreshTokenMapper;
        this.passwordEncoder = passwordEncoder;
        this.idGenerator = idGenerator;
    }

    @Override
    public Optional<UserDTO> get(long userId) {
        SysUser user = userMapper.selectById(userId);
        if (user == null || Boolean.TRUE.equals(user.getDeleted())) {
            return Optional.empty();
        }
        return Optional.of(toDto(user));
    }

    @Override
    public Optional<UserDTO> getByUsername(String username) {
        SysUser user = userMapper.selectOne(new LambdaQueryWrapper<SysUser>()
                .eq(SysUser::getUsername, username).eq(SysUser::getDeleted, false).last("LIMIT 1"));
        return user == null ? Optional.empty() : Optional.of(toDto(user));
    }

    @Override
    public PageResult<UserDTO> getPage(UserQuery query) {
        int pageNum = Math.max(1, query == null ? 1 : query.pageNum());
        int pageSize = Math.min(200, Math.max(1, query == null ? 20 : query.pageSize()));
        LambdaQueryWrapper<SysUser> wrapper = new LambdaQueryWrapper<SysUser>().eq(SysUser::getDeleted, false);
        if (query != null) {
            if (query.keyword() != null && !query.keyword().isBlank()) {
                wrapper.and(w -> w.like(SysUser::getUsername, query.keyword())
                        .or().like(SysUser::getNickname, query.keyword())
                        .or().like(SysUser::getRealName, query.keyword())
                        .or().like(SysUser::getMobile, query.keyword())
                        .or().like(SysUser::getEmail, query.keyword()));
            }
            if (query.status() != null && !query.status().isBlank()) {
                wrapper.eq(SysUser::getStatus, query.status());
            }
            if (query.mfaEnabled() != null) {
                wrapper.eq(SysUser::getMfaEnabled, query.mfaEnabled());
            }
            if (query.orgId() != null) {
                Set<Long> orgIds = new HashSet<>();
                orgIds.add(query.orgId());
                if (Boolean.TRUE.equals(query.includeSubOrg())) {
                    OrgNode node = orgNodeMapper.selectById(query.orgId());
                    if (node != null && node.getPath() != null) {
                        for (OrgNode child : orgNodeMapper.selectList(new LambdaQueryWrapper<OrgNode>()
                                .likeRight(OrgNode::getPath, node.getPath()).eq(OrgNode::getDeleted, false))) {
                            orgIds.add(child.getId());
                        }
                    }
                }
                List<Long> userIds = userOrgMapper.selectList(new LambdaQueryWrapper<UserOrg>()
                                .in(UserOrg::getOrgId, orgIds).eq(UserOrg::getDeleted, false)).stream()
                        .map(UserOrg::getUserId).distinct().toList();
                if (userIds.isEmpty()) {
                    return PageResult.from(pageNum, pageSize, 0L, List.of());
                }
                wrapper.in(SysUser::getId, userIds);
            }
        }
        wrapper.orderByDesc(SysUser::getId);
        Page<SysUser> page = userMapper.selectPage(new Page<>(pageNum, pageSize), wrapper);
        return PageResult.from(pageNum, pageSize, page.getTotal(),
                page.getRecords().stream().map(this::toDto).toList());
    }

    @Override
    @Transactional
    public long add(UserSaveCmd cmd) {
        if (cmd.username() == null || cmd.username().isBlank()) {
            throw new BusinessException(IamErrorCode.LOGIN_FAILED);
        }
        ensureUnique(cmd.username(), cmd.mobile(), cmd.email(), null);
        SysUser user = new SysUser();
        user.setId(idGenerator.nextId());
        user.setUsername(cmd.username());
        user.setNickname(cmd.nickname());
        user.setRealName(cmd.realName());
        user.setMobile(cmd.mobile());
        user.setEmail(cmd.email());
        user.setRemark(cmd.remark());
        user.setUserType("PERSON");
        user.setStatus("PENDING");
        user.setPasswordHash(passwordEncoder.encode(randomPassword()));
        user.setMustChangePassword(true);
        user.setMfaEnabled(false);
        user.setSource("LOCAL");
        user.setSuperAdmin(false);
        user.setTokenVersion(0);
        user.setFailCount(0);
        Instant now = Instant.now();
        Long operator = currentUserId();
        user.setCreatedAt(now);
        user.setCreatedBy(operator);
        user.setUpdatedAt(now);
        user.setUpdatedBy(operator);
        user.setVersion(0);
        user.setDeleted(false);
        userMapper.insert(user);
        assignOrgs(user.getId(), cmd.orgs());
        return user.getId();
    }

    @Override
    @Transactional
    public void up(UserSaveCmd cmd) {
        if (cmd.id() == null) {
            throw new BusinessException(IamErrorCode.USER_NOT_FOUND);
        }
        SysUser user = requireUser(cmd.id());
        ensureUnique(cmd.username(), cmd.mobile(), cmd.email(), cmd.id());
        user.setUsername(cmd.username());
        user.setNickname(cmd.nickname());
        user.setRealName(cmd.realName());
        user.setMobile(cmd.mobile());
        user.setEmail(cmd.email());
        user.setRemark(cmd.remark());
        user.setUpdatedAt(Instant.now());
        user.setUpdatedBy(currentUserId());
        userMapper.updateById(user);
        if (cmd.orgs() != null) {
            userOrgMapper.update(null, new LambdaUpdateWrapper<UserOrg>()
                    .eq(UserOrg::getUserId, cmd.id()).eq(UserOrg::getDeleted, false)
                    .set(UserOrg::getDeleted, true).set(UserOrg::getUpdatedAt, Instant.now()));
            assignOrgs(cmd.id(), cmd.orgs());
        }
    }

    @Override
    @Transactional
    public void del(long userId) {
        requireUser(userId);
        long employed = employeeMapper.selectCount(new LambdaQueryWrapper<Employee>()
                .eq(Employee::getUserId, userId).isNull(Employee::getLeaveDate)
                .eq(Employee::getDeleted, false));
        if (employed > 0) {
            throw new BusinessException(IamErrorCode.USER_STILL_EMPLOYED);
        }
        Instant now = Instant.now();
        userMapper.update(null, new LambdaUpdateWrapper<SysUser>().eq(SysUser::getId, userId)
                .set(SysUser::getDeleted, true).set(SysUser::getStatus, "DISABLED")
                .set(SysUser::getUpdatedAt, now).set(SysUser::getUpdatedBy, currentUserId())
                .set(SysUser::getTokenVersion, (userMapper.selectById(userId).getTokenVersion() == null
                        ? 0 : userMapper.selectById(userId).getTokenVersion()) + 1));
        userOrgMapper.update(null, new LambdaUpdateWrapper<UserOrg>().eq(UserOrg::getUserId, userId)
                .set(UserOrg::getDeleted, true).set(UserOrg::getUpdatedAt, now));
        userRoleMapper.update(null, new LambdaUpdateWrapper<UserRole>().eq(UserRole::getUserId, userId)
                .eq(UserRole::getStatus, "ACTIVE").set(UserRole::getStatus, "REVOKED")
                .set(UserRole::getUpdatedAt, now));
    }

    @Override
    @Transactional
    public void disable(long userId, boolean disabled, String reason) {
        SysUser user = requireUser(userId);
        Instant now = Instant.now();
        LambdaUpdateWrapper<SysUser> update = new LambdaUpdateWrapper<SysUser>().eq(SysUser::getId, userId)
                .set(SysUser::getStatus, disabled ? "DISABLED" : "ACTIVE")
                .set(SysUser::getUpdatedAt, now).set(SysUser::getUpdatedBy, currentUserId());
        if (disabled) {
            update.set(SysUser::getTokenVersion, (user.getTokenVersion() == null ? 0 : user.getTokenVersion()) + 1);
        }
        userMapper.update(null, update);
    }

    @Override
    @Transactional
    public void unlock(long userId, String reason) {
        SysUser user = requireUser(userId);
        userMapper.update(null, new LambdaUpdateWrapper<SysUser>().eq(SysUser::getId, userId)
                .set(SysUser::getFailCount, 0).set(SysUser::getLockedUntil, null)
                .set(SysUser::getTokenVersion, (user.getTokenVersion() == null ? 0 : user.getTokenVersion()) + 1)
                .set(SysUser::getUpdatedAt, Instant.now()).set(SysUser::getUpdatedBy, currentUserId()));
    }

    @Override
    @Transactional
    public String resetPassword(long userId) {
        SysUser user = requireUser(userId);
        String plain = randomPassword();
        Instant now = Instant.now();
        int version = (user.getTokenVersion() == null ? 0 : user.getTokenVersion()) + 1;
        userMapper.update(null, new LambdaUpdateWrapper<SysUser>().eq(SysUser::getId, userId)
                .set(SysUser::getPasswordHash, passwordEncoder.encode(plain))
                .set(SysUser::getMustChangePassword, true)
                .set(SysUser::getTokenVersion, version)
                .set(SysUser::getUpdatedAt, now)
                .set(SysUser::getUpdatedBy, currentUserId()));
        authSessionMapper.update(null, new LambdaUpdateWrapper<AuthSession>()
                .eq(AuthSession::getUserId, userId).eq(AuthSession::getStatus, "ACTIVE")
                .set(AuthSession::getStatus, "REVOKED")
                .set(AuthSession::getRevokedReason, "PASSWORD_RESET")
                .set(AuthSession::getUpdatedAt, now));
        authRefreshTokenMapper.update(null, new LambdaUpdateWrapper<AuthRefreshToken>()
                .eq(AuthRefreshToken::getStatus, "ACTIVE")
                .inSql(AuthRefreshToken::getSessionId,
                        "SELECT id FROM eaio_iam.auth_session WHERE user_id = " + userId)
                .set(AuthRefreshToken::getStatus, "REVOKED")
                .set(AuthRefreshToken::getUsedAt, now));
        return plain;
    }

    @Override
    public List<UserBriefDTO> batchGet(Collection<Long> userIds) {
        if (userIds == null || userIds.isEmpty()) {
            return List.of();
        }
        return userMapper.selectList(new LambdaQueryWrapper<SysUser>()
                        .in(SysUser::getId, userIds).eq(SysUser::getDeleted, false)).stream()
                .map(u -> new UserBriefDTO(u.getId(), u.getUsername(), u.getNickname(), u.getRealName(),
                        u.getMobile())).toList();
    }

    private void assignOrgs(Long userId, List<UserOrgCmd> orgs) {
        if (orgs == null || orgs.isEmpty()) {
            return;
        }
        Instant now = Instant.now();
        Long operator = currentUserId();
        boolean hasPrimary = orgs.stream().anyMatch(org -> Boolean.TRUE.equals(org.primaryOrg()));
        int index = 0;
        for (UserOrgCmd cmd : orgs) {
            if (cmd.orgId() == null) {
                continue;
            }
            UserOrg row = new UserOrg();
            row.setId(idGenerator.nextId());
            row.setUserId(userId);
            row.setOrgId(cmd.orgId());
            row.setPositionId(cmd.positionId());
            row.setIsPrimary(hasPrimary ? Boolean.TRUE.equals(cmd.primaryOrg()) : index == 0);
            row.setStatus("ACTIVE");
            row.setCreatedAt(now);
            row.setCreatedBy(operator);
            row.setUpdatedAt(now);
            row.setUpdatedBy(operator);
            row.setVersion(0);
            row.setDeleted(false);
            userOrgMapper.insert(row);
            index++;
        }
    }

    private UserDTO toDto(SysUser user) {
        List<UserOrgDTO> orgs = new ArrayList<>();
        for (UserOrg link : userOrgMapper.selectList(new LambdaQueryWrapper<UserOrg>()
                .eq(UserOrg::getUserId, user.getId()).eq(UserOrg::getDeleted, false))) {
            OrgNode node = orgNodeMapper.selectById(link.getOrgId());
            orgs.add(new UserOrgDTO(link.getOrgId(), node == null ? null : node.getName(),
                    link.getIsPrimary(), link.getStatus()));
        }
        List<RoleBriefDTO> roles = new ArrayList<>();
        Set<Long> roleIds = new HashSet<>();
        for (UserRole link : userRoleMapper.selectList(new LambdaQueryWrapper<UserRole>()
                .eq(UserRole::getUserId, user.getId()).eq(UserRole::getStatus, "ACTIVE")
                .eq(UserRole::getDeleted, false))) {
            roleIds.add(link.getRoleId());
        }
        for (Role role : roleMapper.selectList(new LambdaQueryWrapper<Role>()
                .in(!roleIds.isEmpty(), Role::getId, roleIds).eq(Role::getDeleted, false))) {
            if (roleIds.contains(role.getId())) {
                roles.add(new RoleBriefDTO(role.getId(), role.getCode(), role.getName()));
            }
        }
        return new UserDTO(user.getId(), user.getUsername(), user.getNickname(), user.getRealName(),
                user.getMobile(), user.getEmail(), user.getUserType(), user.getStatus(),
                Boolean.TRUE.equals(user.getMfaEnabled()), Boolean.TRUE.equals(user.getSuperAdmin()),
                user.getSource(), user.getLastLoginAt(), user.getLockedUntil(), orgs, roles);
    }

    private SysUser requireUser(long userId) {
        SysUser user = userMapper.selectById(userId);
        if (user == null || Boolean.TRUE.equals(user.getDeleted())) {
            throw new BusinessException(IamErrorCode.USER_NOT_FOUND);
        }
        return user;
    }

    private void ensureUnique(String username, String mobile, String email, Long excludeId) {
        if (username != null && !username.isBlank()
                && userMapper.selectCount(new LambdaQueryWrapper<SysUser>().eq(SysUser::getUsername, username)
                .ne(excludeId != null, SysUser::getId, excludeId).eq(SysUser::getDeleted, false)) > 0) {
            throw new BusinessException(IamErrorCode.USERNAME_DUPLICATED);
        }
        if (mobile != null && !mobile.isBlank()
                && userMapper.selectCount(new LambdaQueryWrapper<SysUser>().eq(SysUser::getMobile, mobile)
                .ne(excludeId != null, SysUser::getId, excludeId).eq(SysUser::getDeleted, false)) > 0) {
            throw new BusinessException(IamErrorCode.MOBILE_DUPLICATED);
        }
        if (email != null && !email.isBlank()
                && userMapper.selectCount(new LambdaQueryWrapper<SysUser>().eq(SysUser::getEmail, email)
                .ne(excludeId != null, SysUser::getId, excludeId).eq(SysUser::getDeleted, false)) > 0) {
            throw new BusinessException(IamErrorCode.EMAIL_DUPLICATED);
        }
    }

    private static String randomPassword() {
        byte[] bytes = new byte[9];
        RANDOM.nextBytes(bytes);
        return "A1" + Base64.getUrlEncoder().withoutPadding().encodeToString(bytes);
    }

    private static Long currentUserId() {
        return TenantContextHolder.get() == null ? null : TenantContextHolder.get().userId();
    }
}
