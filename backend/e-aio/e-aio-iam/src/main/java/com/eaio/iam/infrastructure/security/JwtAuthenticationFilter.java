package com.eaio.iam.infrastructure.security;

import com.eaio.common.exception.BusinessException;
import com.eaio.iam.api.PermissionApi;
import com.eaio.iam.api.dto.TenantContext;
import com.eaio.iam.application.context.TenantContextHolder;
import com.eaio.iam.infrastructure.persistence.entity.AuthSession;
import com.eaio.iam.infrastructure.persistence.entity.OrgNode;
import com.eaio.iam.infrastructure.persistence.entity.SysUser;
import com.eaio.iam.infrastructure.persistence.mapper.AuthSessionMapper;
import com.eaio.iam.infrastructure.persistence.mapper.OrgNodeMapper;
import com.eaio.iam.infrastructure.persistence.mapper.SysUserMapper;
import com.baomidou.mybatisplus.core.conditions.query.LambdaQueryWrapper;
import jakarta.servlet.FilterChain;
import jakarta.servlet.ServletException;
import jakarta.servlet.http.HttpServletRequest;
import jakarta.servlet.http.HttpServletResponse;
import org.springframework.boot.autoconfigure.condition.ConditionalOnProperty;
import org.springframework.security.authentication.UsernamePasswordAuthenticationToken;
import org.springframework.security.core.authority.SimpleGrantedAuthority;
import org.springframework.security.core.context.SecurityContextHolder;
import org.springframework.stereotype.Component;
import org.springframework.web.filter.OncePerRequestFilter;

import java.io.IOException;
import java.util.ArrayList;
import java.util.List;

@Component
@ConditionalOnProperty(name = "spring.datasource.url")
public class JwtAuthenticationFilter extends OncePerRequestFilter {

    private final JwtService jwtService;
    private final SysUserMapper userMapper;
    private final AuthSessionMapper sessionMapper;
    private final PermissionApi permissionApi;
    private final OrgNodeMapper orgNodeMapper;

    public JwtAuthenticationFilter(JwtService jwtService, SysUserMapper userMapper,
                                   AuthSessionMapper sessionMapper, PermissionApi permissionApi,
                                   OrgNodeMapper orgNodeMapper) {
        this.jwtService = jwtService;
        this.userMapper = userMapper;
        this.sessionMapper = sessionMapper;
        this.permissionApi = permissionApi;
        this.orgNodeMapper = orgNodeMapper;
    }

    @Override
    protected void doFilterInternal(HttpServletRequest request, HttpServletResponse response,
                                    FilterChain filterChain) throws ServletException, IOException {
        try {
            String header = request.getHeader("Authorization");
            if (header != null && header.startsWith("Bearer ")) {
                authenticate(header.substring(7).trim());
            }
            filterChain.doFilter(request, response);
        } finally {
            TenantContextHolder.clear();
            SecurityContextHolder.clearContext();
        }
    }

    private void authenticate(String token) {
        try {
            JwtService.Claims claims = jwtService.verify(token);
            SysUser user = userMapper.selectById(claims.userId());
            if (user == null || Boolean.TRUE.equals(user.getDeleted())
                    || !"ACTIVE".equals(user.getStatus())) {
                return;
            }
            int tokenVersion = user.getTokenVersion() == null ? 0 : user.getTokenVersion();
            if (tokenVersion != claims.tokenVersion()) {
                return;
            }
            AuthSession session = sessionMapper.selectOne(new LambdaQueryWrapper<AuthSession>()
                    .eq(AuthSession::getSid, claims.sessionId()).eq(AuthSession::getDeleted, false).last("LIMIT 1"));
            if (session == null || Boolean.TRUE.equals(session.getDeleted())
                    || !"ACTIVE".equals(session.getStatus())
                    || (session.getExpiresAt() != null
                    && !session.getExpiresAt().isAfter(java.time.Instant.now()))
                    || !Long.valueOf(claims.userId()).equals(session.getUserId())) {
                return;
            }
            String orgPath = null;
            if (claims.orgId() != null) {
                OrgNode org = orgNodeMapper.selectById(claims.orgId());
                if (org == null || !"ACTIVE".equals(org.getLifecycle())) {
                    return;
                }
                orgPath = org == null ? null : org.getPath();
            }
            boolean superAdmin = Boolean.TRUE.equals(user.getSuperAdmin());
            TenantContext context = new TenantContext(user.getId(), user.getUsername(), claims.orgId(),
                    orgPath, superAdmin, session.getSid(), tokenVersion);
            TenantContextHolder.set(context);
            List<SimpleGrantedAuthority> authorities = new ArrayList<>();
            for (String code : permissionApi.listPermissions(user.getId())) {
                authorities.add(new SimpleGrantedAuthority(code));
            }
            UsernamePasswordAuthenticationToken authentication = new UsernamePasswordAuthenticationToken(
                    user.getId(), null, authorities);
            SecurityContextHolder.getContext().setAuthentication(authentication);
        } catch (BusinessException ignored) {
            TenantContextHolder.clear();
            SecurityContextHolder.clearContext();
        }
    }
}
