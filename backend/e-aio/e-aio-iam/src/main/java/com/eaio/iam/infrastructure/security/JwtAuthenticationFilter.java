package com.eaio.iam.infrastructure.security;

import com.baomidou.mybatisplus.core.conditions.query.LambdaQueryWrapper;
import com.eaio.common.api.BusinessErrorCode;
import com.eaio.common.api.ErrorCode;
import com.eaio.common.api.ProtocolEndpointPaths;
import com.eaio.common.api.Result;
import com.eaio.common.exception.BusinessException;
import com.eaio.common.json.JsonUtils;
import com.eaio.iam.api.IamErrorCode;
import com.eaio.iam.api.PermissionApi;
import com.eaio.iam.api.dto.TenantContext;
import com.eaio.iam.application.context.TenantContextHolder;
import com.eaio.iam.infrastructure.persistence.entity.AuthSession;
import com.eaio.iam.infrastructure.persistence.entity.OrgNode;
import com.eaio.iam.infrastructure.persistence.entity.SysUser;
import com.eaio.iam.infrastructure.persistence.entity.UserOrg;
import com.eaio.iam.infrastructure.persistence.mapper.AuthSessionMapper;
import com.eaio.iam.infrastructure.persistence.mapper.OrgNodeMapper;
import com.eaio.iam.infrastructure.persistence.mapper.SysUserMapper;
import com.eaio.iam.infrastructure.persistence.mapper.UserOrgMapper;
import jakarta.servlet.FilterChain;
import jakarta.servlet.ServletException;
import jakarta.servlet.http.HttpServletRequest;
import jakarta.servlet.http.HttpServletResponse;
import org.slf4j.MDC;
import org.springframework.boot.autoconfigure.condition.ConditionalOnProperty;
import org.springframework.security.authentication.UsernamePasswordAuthenticationToken;
import org.springframework.security.core.authority.SimpleGrantedAuthority;
import org.springframework.security.core.context.SecurityContextHolder;
import org.springframework.stereotype.Component;
import org.springframework.web.filter.OncePerRequestFilter;

import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.time.Instant;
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
    private final UserOrgMapper userOrgMapper;

    public JwtAuthenticationFilter(JwtService jwtService, SysUserMapper userMapper,
                                   AuthSessionMapper sessionMapper, PermissionApi permissionApi,
                                   OrgNodeMapper orgNodeMapper, UserOrgMapper userOrgMapper) {
        this.jwtService = jwtService;
        this.userMapper = userMapper;
        this.sessionMapper = sessionMapper;
        this.permissionApi = permissionApi;
        this.orgNodeMapper = orgNodeMapper;
        this.userOrgMapper = userOrgMapper;
    }

    @Override
    protected void doFilterInternal(HttpServletRequest request, HttpServletResponse response,
                                    FilterChain filterChain) throws ServletException, IOException {
        try {
            String header = request.getHeader("Authorization");
            String uri = request.getRequestURI();
            String contextPath = request.getContextPath();
            if (contextPath != null && !contextPath.isEmpty() && uri.startsWith(contextPath)) {
                uri = uri.substring(contextPath.length());
            }
            if (!isPublicPath(uri) && header != null && header.startsWith("Bearer ")) {
                authenticate(header.substring(7).trim(), request);
            }
            filterChain.doFilter(request, response);
        } catch (ContextException ex) {
            writeError(response, ex.errorCode);
        } finally {
            TenantContextHolder.clear();
            SecurityContextHolder.clearContext();
        }
    }

    private void authenticate(String token, HttpServletRequest request) {
        JwtService.Claims claims;
        try {
            claims = jwtService.verify(token);
        } catch (BusinessException ex) {
            throw new ContextException(ErrorCode.UNAUTHORIZED);
        }
        SysUser user = userMapper.selectById(claims.userId());
        if (user == null || Boolean.TRUE.equals(user.getDeleted())
                || !"ACTIVE".equals(user.getStatus())) {
            throw new ContextException(ErrorCode.UNAUTHORIZED);
        }
        int tokenVersion = user.getTokenVersion() == null ? 0 : user.getTokenVersion();
        if (tokenVersion != claims.tokenVersion()) {
            throw new ContextException(ErrorCode.UNAUTHORIZED);
        }
        String requestUri = request.getRequestURI();
        String contextPath = request.getContextPath();
        if (contextPath != null && !contextPath.isEmpty() && requestUri.startsWith(contextPath)) {
            requestUri = requestUri.substring(contextPath.length());
        }
        if (claims.scope() != null && List.of(claims.scope().split("\\s+")).contains("pwd_change")
                && !"/iam/auth/ChangePassword".equals(requestUri)) {
            throw new ContextException(ErrorCode.FORBIDDEN);
        }
        AuthSession session = sessionMapper.selectOne(new LambdaQueryWrapper<AuthSession>()
                .eq(AuthSession::getSid, claims.sessionId()).eq(AuthSession::getDeleted, false).last("LIMIT 1"));
        if (session == null || Boolean.TRUE.equals(session.getDeleted())
                || !"ACTIVE".equals(session.getStatus())
                || (session.getExpiresAt() != null && !session.getExpiresAt().isAfter(Instant.now()))
                || !Long.valueOf(claims.userId()).equals(session.getUserId())) {
            throw new ContextException(ErrorCode.UNAUTHORIZED);
        }
        boolean superAdmin = Boolean.TRUE.equals(user.getSuperAdmin());
        Long orgId = claims.orgId();
        String headerOrg = request.getHeader("X-Org-Id");
        if (headerOrg != null && !headerOrg.isBlank()) {
            try {
                orgId = Long.parseLong(headerOrg.trim());
            } catch (NumberFormatException ex) {
                throw new ContextException(IamErrorCode.TENANT_CONTEXT_INVALID);
            }
            if (orgId <= 0) {
                throw new ContextException(IamErrorCode.TENANT_CONTEXT_INVALID);
            }
        }
        String orgPath = null;
        if (orgId != null) {
            OrgNode org = orgNodeMapper.selectById(orgId);
            if (org == null || Boolean.TRUE.equals(org.getDeleted())) {
                throw new ContextException(IamErrorCode.TENANT_CONTEXT_INVALID);
            }
            if (!"ACTIVE".equals(org.getLifecycle())) {
                throw new ContextException(IamErrorCode.ORG_STATE_NOT_ALLOWED);
            }
            if (!superAdmin) {
                long membership = userOrgMapper.selectCount(new LambdaQueryWrapper<UserOrg>()
                        .eq(UserOrg::getUserId, user.getId()).eq(UserOrg::getOrgId, orgId)
                        .eq(UserOrg::getStatus, "ACTIVE").eq(UserOrg::getDeleted, false));
                if (membership == 0) {
                    throw new ContextException(IamErrorCode.TENANT_CONTEXT_INVALID);
                }
            }
            orgPath = org.getPath();
        } else if (headerOrg != null && !headerOrg.isBlank()) {
            throw new ContextException(IamErrorCode.TENANT_CONTEXT_INVALID);
        }
        TenantContext context = new TenantContext(user.getId(), user.getUsername(), orgId,
                orgPath, superAdmin, session.getSid(), tokenVersion);
        TenantContextHolder.set(context);
        if (user.getId() != null) {
            MDC.put("userId", String.valueOf(user.getId()));
        }
        if (orgId != null) {
            MDC.put("orgId", String.valueOf(orgId));
        }
        List<SimpleGrantedAuthority> authorities = new ArrayList<>();
        for (String code : permissionApi.listPermissions(user.getId())) {
            authorities.add(new SimpleGrantedAuthority(code));
        }
        UsernamePasswordAuthenticationToken authentication = new UsernamePasswordAuthenticationToken(
                user.getId(), null, authorities);
        SecurityContextHolder.getContext().setAuthentication(authentication);
    }

    private static boolean isPublicPath(String uri) {
        return "/iam/auth/Login".equals(uri) || "/iam/auth/Refresh".equals(uri)
                || "/iam/auth/Captcha".equals(uri) || "/iam/auth/MfaVerify".equals(uri)
                || "/iam/auth/SsoProviders".equals(uri)
                || "/iam/auth/SsoExchange".equals(uri)
                || ProtocolEndpointPaths.isSaml2Path(uri)
                || "/oauth2/token".equals(uri) || "/oauth2/jwks".equals(uri)
                || "/oauth2/introspect".equals(uri) || "/oauth2/revoke".equals(uri)
                || "/.well-known/openid-configuration".equals(uri)
                || "/.well-known/oauth-authorization-server".equals(uri)
                || uri.startsWith("/actuator/");
    }

    private static void writeError(HttpServletResponse response, BusinessErrorCode errorCode) throws IOException {
        response.setStatus(HttpServletResponse.SC_OK);
        response.setContentType("application/json;charset=UTF-8");
        Result<Void> body = Result.fail(errorCode.getCode(), errorCode.getMessage());
        body.setTraceId(MDC.get("traceId"));
        response.getOutputStream().write(JsonUtils.toJson(body).getBytes(StandardCharsets.UTF_8));
    }

    private static final class ContextException extends RuntimeException {
        private final BusinessErrorCode errorCode;

        private ContextException(BusinessErrorCode errorCode) {
            this.errorCode = errorCode;
        }
    }
}
