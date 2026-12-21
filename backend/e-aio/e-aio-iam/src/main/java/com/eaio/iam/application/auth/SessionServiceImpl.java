package com.eaio.iam.application.auth;

import com.baomidou.mybatisplus.core.conditions.query.LambdaQueryWrapper;
import com.baomidou.mybatisplus.core.conditions.update.LambdaUpdateWrapper;
import com.baomidou.mybatisplus.extension.plugins.pagination.Page;
import com.eaio.common.api.PageResult;
import com.eaio.common.exception.BusinessException;
import com.eaio.iam.api.IamErrorCode;
import com.eaio.iam.api.dto.AuthSessionDTO;
import com.eaio.iam.api.dto.SessionQuery;
import com.eaio.iam.api.dto.SessionRevokeCmd;
import com.eaio.iam.api.dto.SessionRevokeAllCmd;
import com.eaio.iam.application.context.TenantContextHolder;
import com.eaio.iam.infrastructure.persistence.entity.AuthRefreshToken;
import com.eaio.iam.infrastructure.persistence.entity.AuthSession;
import com.eaio.iam.infrastructure.persistence.entity.SysUser;
import com.eaio.iam.infrastructure.persistence.mapper.AuthRefreshTokenMapper;
import com.eaio.iam.infrastructure.persistence.mapper.AuthSessionMapper;
import com.eaio.iam.infrastructure.persistence.mapper.SysUserMapper;
import org.springframework.boot.autoconfigure.condition.ConditionalOnProperty;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.time.Instant;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.stream.Collectors;

@Service
@ConditionalOnProperty(name = "spring.datasource.url")
public class SessionServiceImpl {

    private final AuthSessionMapper sessionMapper;
    private final AuthRefreshTokenMapper refreshTokenMapper;
    private final SysUserMapper userMapper;

    public SessionServiceImpl(AuthSessionMapper sessionMapper, AuthRefreshTokenMapper refreshTokenMapper,
                              SysUserMapper userMapper) {
        this.sessionMapper = sessionMapper;
        this.refreshTokenMapper = refreshTokenMapper;
        this.userMapper = userMapper;
    }

    public PageResult<AuthSessionDTO> getPage(SessionQuery query) {
        int pageNum = Math.max(1, query == null ? 1 : query.pageNum());
        int pageSize = Math.min(200, Math.max(1, query == null ? 20 : query.pageSize()));
        LambdaQueryWrapper<AuthSession> wrapper = new LambdaQueryWrapper<AuthSession>()
                .eq(AuthSession::getDeleted, false);
        if (query != null) {
            if (query.userId() != null) {
                wrapper.eq(AuthSession::getUserId, query.userId());
            }
            if (query.status() != null && !query.status().isBlank()) {
                wrapper.eq(AuthSession::getStatus, query.status());
            }
            if (query.keyword() != null && !query.keyword().isBlank()) {
                String keyword = query.keyword();
                List<Long> userIds = userMapper.selectList(new LambdaQueryWrapper<SysUser>()
                                .eq(SysUser::getDeleted, false)
                                .and(w -> w.like(SysUser::getUsername, keyword)
                                        .or().like(SysUser::getNickname, keyword)
                                        .or().like(SysUser::getRealName, keyword)))
                        .stream().map(SysUser::getId).toList();
                wrapper.and(w -> {
                    w.like(AuthSession::getLoginIp, keyword)
                            .or().like(AuthSession::getDevice, keyword)
                            .or().like(AuthSession::getUserAgent, keyword);
                    if (!userIds.isEmpty()) {
                        w.or().in(AuthSession::getUserId, userIds);
                    }
                });
            }
        }
        applyOrder(wrapper, query == null ? null : query.orderBy());
        Page<AuthSession> page = sessionMapper.selectPage(new Page<>(pageNum, pageSize), wrapper);
        Set<Long> userIds = page.getRecords().stream().map(AuthSession::getUserId)
                .filter(java.util.Objects::nonNull).collect(Collectors.toSet());
        Map<Long, String> usernames = new HashMap<>();
        if (!userIds.isEmpty()) {
            for (SysUser user : userMapper.selectBatchIds(userIds)) {
                usernames.put(user.getId(), user.getUsername());
            }
        }
        List<AuthSessionDTO> records = page.getRecords().stream()
                .map(session -> toDto(session, usernames.get(session.getUserId()))).toList();
        return PageResult.from(pageNum, pageSize, page.getTotal(), records);
    }

    @Transactional
    public void revoke(SessionRevokeCmd cmd) {
        if (cmd.reason() == null || cmd.reason().isBlank()) {
            throw new BusinessException(IamErrorCode.AUTHZ_CONFIG_INVALID, "撤销理由必填");
        }
        AuthSession session = sessionMapper.selectById(cmd.sessionId());
        if (session == null || Boolean.TRUE.equals(session.getDeleted())) {
            throw new BusinessException(IamErrorCode.SESSION_NOT_FOUND);
        }
        if ("REVOKED".equals(session.getStatus())) {
            return;
        }
        Instant now = Instant.now();
        String reason = cmd.reason().trim();
        if (reason.length() > 32) {
            reason = reason.substring(0, 32);
        }
        sessionMapper.update(null, new LambdaUpdateWrapper<AuthSession>()
                .eq(AuthSession::getId, session.getId())
                .set(AuthSession::getStatus, "REVOKED")
                .set(AuthSession::getRevokedReason, reason)
                .set(AuthSession::getUpdatedAt, now)
                .set(AuthSession::getUpdatedBy, currentUserId()));
        if (session.getRefreshFamilyId() != null) {
            refreshTokenMapper.update(null, new LambdaUpdateWrapper<AuthRefreshToken>()
                    .eq(AuthRefreshToken::getFamilyId, session.getRefreshFamilyId())
                    .eq(AuthRefreshToken::getStatus, "ACTIVE")
                    .set(AuthRefreshToken::getStatus, "REVOKED"));
        }
    }

    @Transactional
    public int revokeAll(SessionRevokeAllCmd cmd) {
        if (cmd == null || cmd.userId() == null) {
            throw new BusinessException(IamErrorCode.SESSION_NOT_FOUND);
        }
        Instant now = Instant.now();
        List<AuthSession> sessions = sessionMapper.selectList(new LambdaQueryWrapper<AuthSession>()
                .eq(AuthSession::getUserId, cmd.userId()).eq(AuthSession::getStatus, "ACTIVE")
                .eq(AuthSession::getDeleted, false));
        String reason = cmd.reason() == null || cmd.reason().isBlank() ? "管理员批量下线" : cmd.reason().trim();
        if (reason.length() > 32) {
            reason = reason.substring(0, 32);
        }
        Long operator = currentUserId();
        for (AuthSession session : sessions) {
            sessionMapper.update(null, new LambdaUpdateWrapper<AuthSession>()
                    .eq(AuthSession::getId, session.getId())
                    .set(AuthSession::getStatus, "REVOKED")
                    .set(AuthSession::getRevokedReason, reason)
                    .set(AuthSession::getUpdatedAt, now)
                    .set(AuthSession::getUpdatedBy, operator));
            if (session.getRefreshFamilyId() != null) {
                refreshTokenMapper.update(null, new LambdaUpdateWrapper<AuthRefreshToken>()
                        .eq(AuthRefreshToken::getFamilyId, session.getRefreshFamilyId())
                        .eq(AuthRefreshToken::getStatus, "ACTIVE")
                        .set(AuthRefreshToken::getStatus, "REVOKED"));
            }
        }
        return sessions.size();
    }

    private AuthSessionDTO toDto(AuthSession session, String username) {
        Instant revokedAt = "REVOKED".equals(session.getStatus()) ? session.getUpdatedAt() : null;
        return new AuthSessionDTO(session.getId(), session.getUserId(), username, session.getOrgId(),
                session.getLoginIp(), session.getDevice(), session.getStatus(), session.getCreatedAt(),
                session.getLastSeenAt(), session.getExpiresAt(), revokedAt);
    }

    private void applyOrder(LambdaQueryWrapper<AuthSession> wrapper, String orderBy) {
        String key = "createdAt";
        boolean desc = true;
        if (orderBy != null && !orderBy.isBlank()) {
            String[] parts = orderBy.trim().split("\\s+");
            key = parts[0];
            desc = parts.length <= 1 || "desc".equalsIgnoreCase(parts[1]);
        }
        switch (key) {
            case "lastSeenAt" -> {
                if (desc) {
                    wrapper.orderByDesc(AuthSession::getLastSeenAt);
                } else {
                    wrapper.orderByAsc(AuthSession::getLastSeenAt);
                }
            }
            case "expiresAt" -> {
                if (desc) {
                    wrapper.orderByDesc(AuthSession::getExpiresAt);
                } else {
                    wrapper.orderByAsc(AuthSession::getExpiresAt);
                }
            }
            case "status" -> {
                if (desc) {
                    wrapper.orderByDesc(AuthSession::getStatus);
                } else {
                    wrapper.orderByAsc(AuthSession::getStatus);
                }
            }
            case "updatedAt" -> {
                if (desc) {
                    wrapper.orderByDesc(AuthSession::getUpdatedAt);
                } else {
                    wrapper.orderByAsc(AuthSession::getUpdatedAt);
                }
            }
            default -> {
                if (desc) {
                    wrapper.orderByDesc(AuthSession::getCreatedAt);
                } else {
                    wrapper.orderByAsc(AuthSession::getCreatedAt);
                }
            }
        }
        wrapper.orderByDesc(AuthSession::getId);
    }

    private static Long currentUserId() {
        return TenantContextHolder.get() == null ? null : TenantContextHolder.get().userId();
    }
}
