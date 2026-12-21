package com.eaio.iam.infrastructure.web;

import com.baomidou.mybatisplus.core.conditions.query.LambdaQueryWrapper;
import com.baomidou.mybatisplus.core.conditions.update.LambdaUpdateWrapper;
import com.eaio.common.exception.BusinessException;
import com.eaio.common.json.JsonUtils;
import com.eaio.iam.api.AuthnApi;
import com.eaio.iam.api.dto.OAuth2AuthorizeQuery;
import com.eaio.iam.api.dto.OAuth2IntrospectCmd;
import com.eaio.iam.api.dto.OAuth2TokenCmd;
import com.eaio.iam.api.dto.RefreshCmd;
import com.eaio.iam.api.dto.TokenDTO;
import com.eaio.iam.infrastructure.persistence.entity.AuthRefreshToken;
import com.eaio.iam.infrastructure.persistence.entity.AuthSession;
import com.eaio.iam.infrastructure.persistence.mapper.AuthRefreshTokenMapper;
import com.eaio.iam.infrastructure.persistence.mapper.AuthSessionMapper;
import com.eaio.iam.infrastructure.security.JwtService;
import jakarta.servlet.http.HttpServletRequest;
import org.springframework.boot.autoconfigure.condition.ConditionalOnProperty;
import org.springframework.core.io.ByteArrayResource;
import org.springframework.core.io.Resource;
import org.springframework.http.HttpHeaders;
import org.springframework.http.HttpStatus;
import org.springframework.http.MediaType;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestMethod;
import org.springframework.web.bind.annotation.RestController;

import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.security.MessageDigest;
import java.security.NoSuchAlgorithmException;
import java.time.Instant;
import java.util.Base64;
import java.util.HexFormat;
import java.util.LinkedHashMap;
import java.util.Locale;
import java.util.Map;

@RestController
@RequestMapping("/oauth2")
@ConditionalOnProperty(name = "spring.datasource.url")
public class OAuth2Controller {

    private final AuthnApi authnApi;
    private final JwtService jwtService;
    private final AuthSessionMapper sessionMapper;
    private final AuthRefreshTokenMapper refreshTokenMapper;

    public OAuth2Controller(AuthnApi authnApi, JwtService jwtService,
                            AuthSessionMapper sessionMapper, AuthRefreshTokenMapper refreshTokenMapper) {
        this.authnApi = authnApi;
        this.jwtService = jwtService;
        this.sessionMapper = sessionMapper;
        this.refreshTokenMapper = refreshTokenMapper;
    }

    @PostMapping("/token")
    public ResponseEntity<Resource> token(HttpServletRequest request) {
        OAuth2TokenCmd cmd;
        try {
            cmd = readTokenCmd(request);
        } catch (RuntimeException ex) {
            return oauthError(HttpStatus.BAD_REQUEST, "invalid_request", "请求体解析失败");
        }
        if (cmd == null || isBlank(cmd.grantType())) {
            return oauthError(HttpStatus.BAD_REQUEST, "invalid_request", "缺少 grant_type");
        }
        return switch (cmd.grantType().trim()) {
            case "refresh_token" -> handleRefresh(cmd);
            case "client_credentials" -> handleClientCredentials(cmd);
            case "authorization_code" -> handleAuthorizationCode(cmd);
            default -> oauthError(HttpStatus.BAD_REQUEST, "unsupported_grant_type",
                    "不支持的 grant_type: " + cmd.grantType());
        };
    }

    @PostMapping("/introspect")
    public ResponseEntity<Resource> introspect(HttpServletRequest request) {
        OAuth2IntrospectCmd cmd;
        try {
            cmd = readIntrospectCmd(request);
        } catch (RuntimeException ex) {
            return oauthError(HttpStatus.BAD_REQUEST, "invalid_request", "请求体解析失败");
        }
        if (cmd == null || isBlank(cmd.token())) {
            return oauthError(HttpStatus.BAD_REQUEST, "invalid_request", "缺少 token");
        }
        Map<String, Object> info = introspectToken(cmd.token().trim());
        return raw(HttpStatus.OK, JsonUtils.toJson(info));
    }

    @PostMapping("/revoke")
    public ResponseEntity<Resource> revoke(HttpServletRequest request) {
        String token;
        try {
            if (isJson(request)) {
                String body = readBody(request);
                token = null;
                if (!body.isBlank()) {
                    Map<String, Object> map = JsonUtils.toMap(body);
                    Object value = map == null ? null : map.get("token");
                    token = value == null ? null : String.valueOf(value);
                }
            } else {
                token = request.getParameter("token");
            }
        } catch (RuntimeException ex) {
            return oauthError(HttpStatus.BAD_REQUEST, "invalid_request", "请求体解析失败");
        }
        if (isBlank(token)) {
            return oauthError(HttpStatus.BAD_REQUEST, "invalid_request", "缺少 token");
        }
        revokeToken(token.trim());
        return raw(HttpStatus.OK, "");
    }

    @RequestMapping(value = "/authorize", method = {RequestMethod.GET, RequestMethod.POST})
    public ResponseEntity<Resource> authorize(HttpServletRequest request) {
        OAuth2AuthorizeQuery query = new OAuth2AuthorizeQuery(
                request.getParameter("response_type"),
                request.getParameter("client_id"),
                request.getParameter("redirect_uri"),
                request.getParameter("scope"),
                request.getParameter("state"),
                request.getParameter("code_challenge"),
                request.getParameter("code_challenge_method"));
        if (isBlank(query.clientId())) {
            return oauthError(HttpStatus.BAD_REQUEST, "invalid_request", "缺少 client_id");
        }
        if (isBlank(query.redirectUri())) {
            return oauthError(HttpStatus.BAD_REQUEST, "invalid_request", "缺少 redirect_uri");
        }
        if (!"code".equals(query.responseType())) {
            return oauthError(HttpStatus.BAD_REQUEST, "unsupported_response_type",
                    "仅支持 response_type=code");
        }
        if (isBlank(query.codeChallenge()) || !"S256".equals(query.codeChallengeMethod())) {
            return oauthError(HttpStatus.BAD_REQUEST, "invalid_request",
                    "PKCE code_challenge_method=S256 必填");
        }
        return oauthError(HttpStatus.BAD_REQUEST, "unauthorized_client",
                "OAuth2 客户端注册未启用，无法校验 client_id 与 redirect_uri");
    }

    private ResponseEntity<Resource> handleRefresh(OAuth2TokenCmd cmd) {
        if (isBlank(cmd.refreshToken())) {
            return oauthError(HttpStatus.BAD_REQUEST, "invalid_request", "缺少 refresh_token");
        }
        try {
            TokenDTO token = authnApi.refresh(new RefreshCmd(cmd.refreshToken(), null));
            if (token == null || token.accessToken() == null) {
                return oauthError(HttpStatus.BAD_REQUEST, "invalid_grant", "刷新令牌无效");
            }
            Map<String, Object> body = new LinkedHashMap<>();
            body.put("access_token", token.accessToken());
            body.put("token_type", token.tokenType() == null ? "Bearer" : token.tokenType());
            body.put("expires_in", token.expiresIn());
            if (token.refreshToken() != null) {
                body.put("refresh_token", token.refreshToken());
            }
            body.put("scope", "openid profile");
            return raw(HttpStatus.OK, JsonUtils.toJson(body));
        } catch (BusinessException ex) {
            return oauthError(HttpStatus.BAD_REQUEST, "invalid_grant", ex.getMessage());
        }
    }

    private ResponseEntity<Resource> handleClientCredentials(OAuth2TokenCmd cmd) {
        if (isBlank(cmd.clientId()) || isBlank(cmd.clientSecret())) {
            return oauthError(HttpStatus.BAD_REQUEST, "invalid_request", "缺少 client_id 或 client_secret");
        }
        return oauthError(HttpStatus.UNAUTHORIZED, "invalid_client",
                "OAuth2 客户端注册未启用，无法校验 client_credentials");
    }

    private ResponseEntity<Resource> handleAuthorizationCode(OAuth2TokenCmd cmd) {
        if (isBlank(cmd.code()) || isBlank(cmd.clientId()) || isBlank(cmd.redirectUri())) {
            return oauthError(HttpStatus.BAD_REQUEST, "invalid_request",
                    "缺少 code、client_id 或 redirect_uri");
        }
        return oauthError(HttpStatus.BAD_REQUEST, "unsupported_grant_type",
                "authorization_code 授权码流程未在本构建启用");
    }

    private Map<String, Object> introspectToken(String token) {
        Map<String, Object> info = new LinkedHashMap<>();
        info.put("active", false);
        Instant now = Instant.now();
        if (token.indexOf('.') >= 0) {
            try {
                JwtService.Claims claims = jwtService.verify(token);
                AuthSession session = sessionMapper.selectOne(new LambdaQueryWrapper<AuthSession>()
                        .eq(AuthSession::getSid, claims.sessionId())
                        .eq(AuthSession::getDeleted, false)
                        .last("LIMIT 1"));
                if (session != null && "ACTIVE".equals(session.getStatus())
                        && Long.valueOf(claims.userId()).equals(session.getUserId())
                        && (session.getExpiresAt() == null || session.getExpiresAt().isAfter(now))) {
                    Map<String, Object> payload = jwtPayload(token);
                    info.put("active", true);
                    info.put("sub", String.valueOf(claims.userId()));
                    info.put("token_type", "Bearer");
                    info.put("iss", "e-aio");
                    info.put("sid", claims.sessionId());
                    if (claims.orgId() != null) {
                        info.put("org_id", claims.orgId());
                    }
                    if (payload.get("iat") instanceof Number iat) {
                        info.put("iat", iat.longValue());
                    }
                    if (payload.get("exp") instanceof Number exp) {
                        info.put("exp", exp.longValue());
                    }
                }
            } catch (BusinessException ignored) {
                return info;
            }
            return info;
        }
        AuthRefreshToken row = refreshTokenMapper.selectOne(new LambdaQueryWrapper<AuthRefreshToken>()
                .eq(AuthRefreshToken::getTokenHash, sha256(token))
                .last("LIMIT 1"));
        if (row != null && "ACTIVE".equals(row.getStatus()) && row.getUsedAt() == null
                && (row.getExpiresAt() == null || row.getExpiresAt().isAfter(now))) {
            AuthSession session = row.getSessionId() == null ? null : sessionMapper.selectById(row.getSessionId());
            if (session != null && "ACTIVE".equals(session.getStatus())
                    && !Boolean.TRUE.equals(session.getDeleted())
                    && (session.getExpiresAt() == null || session.getExpiresAt().isAfter(now))) {
                info.put("active", true);
                info.put("sub", String.valueOf(session.getUserId()));
                info.put("token_type", "refresh_token");
                info.put("iss", "e-aio");
                info.put("sid", session.getSid());
                if (session.getOrgId() != null) {
                    info.put("org_id", session.getOrgId());
                }
                if (row.getIssuedAt() != null) {
                    info.put("iat", row.getIssuedAt().getEpochSecond());
                }
                if (row.getExpiresAt() != null) {
                    info.put("exp", row.getExpiresAt().getEpochSecond());
                }
            }
        }
        return info;
    }

    private void revokeToken(String token) {
        Instant now = Instant.now();
        if (token.indexOf('.') >= 0) {
            try {
                JwtService.Claims claims = jwtService.verify(token);
                AuthSession session = sessionMapper.selectOne(new LambdaQueryWrapper<AuthSession>()
                        .eq(AuthSession::getSid, claims.sessionId())
                        .eq(AuthSession::getDeleted, false)
                        .last("LIMIT 1"));
                revokeSession(session, now);
            } catch (BusinessException ignored) {
                return;
            }
            return;
        }
        AuthRefreshToken row = refreshTokenMapper.selectOne(new LambdaQueryWrapper<AuthRefreshToken>()
                .eq(AuthRefreshToken::getTokenHash, sha256(token))
                .last("LIMIT 1"));
        if (row == null) {
            return;
        }
        AuthSession session = row.getSessionId() == null ? null : sessionMapper.selectById(row.getSessionId());
        revokeSession(session, now);
        revokeFamilyTokens(row.getFamilyId(), now);
    }

    private void revokeSession(AuthSession session, Instant now) {
        if (session == null) {
            return;
        }
        sessionMapper.update(null, new LambdaUpdateWrapper<AuthSession>()
                .eq(AuthSession::getId, session.getId())
                .set(AuthSession::getStatus, "REVOKED")
                .set(AuthSession::getRevokedReason, "OAUTH2_REVOKE")
                .set(AuthSession::getUpdatedAt, now));
        revokeFamilyTokens(session.getRefreshFamilyId(), now);
    }

    private void revokeFamilyTokens(String familyId, Instant now) {
        if (isBlank(familyId)) {
            return;
        }
        refreshTokenMapper.update(null, new LambdaUpdateWrapper<AuthRefreshToken>()
                .eq(AuthRefreshToken::getFamilyId, familyId)
                .eq(AuthRefreshToken::getStatus, "ACTIVE")
                .set(AuthRefreshToken::getStatus, "REVOKED")
                .set(AuthRefreshToken::getUsedAt, now));
    }

    private OAuth2TokenCmd readTokenCmd(HttpServletRequest request) {
        if (isJson(request)) {
            String body = readBody(request);
            if (body.isBlank()) {
                return new OAuth2TokenCmd(null, null, null, null, null, null, null, null);
            }
            return JsonUtils.fromJson(body, OAuth2TokenCmd.class);
        }
        return new OAuth2TokenCmd(
                request.getParameter("grant_type"),
                request.getParameter("code"),
                request.getParameter("refresh_token"),
                request.getParameter("username"),
                request.getParameter("password"),
                request.getParameter("client_id"),
                request.getParameter("client_secret"),
                request.getParameter("redirect_uri"));
    }

    private OAuth2IntrospectCmd readIntrospectCmd(HttpServletRequest request) {
        if (isJson(request)) {
            String body = readBody(request);
            if (body.isBlank()) {
                return new OAuth2IntrospectCmd(null, null, null, null);
            }
            return JsonUtils.fromJson(body, OAuth2IntrospectCmd.class);
        }
        return new OAuth2IntrospectCmd(
                request.getParameter("token"),
                request.getParameter("token_type_hint"),
                request.getParameter("client_id"),
                request.getParameter("client_secret"));
    }

    private static Map<String, Object> jwtPayload(String token) {
        try {
            String[] parts = token.split("\\.");
            if (parts.length != 3) {
                return Map.of();
            }
            String payload = new String(Base64.getUrlDecoder().decode(parts[1]), StandardCharsets.UTF_8);
            return JsonUtils.toMap(payload);
        } catch (RuntimeException ex) {
            return Map.of();
        }
    }

    private static String readBody(HttpServletRequest request) {
        try {
            return new String(request.getInputStream().readAllBytes(), StandardCharsets.UTF_8);
        } catch (IOException ex) {
            throw new IllegalStateException("读取请求体失败", ex);
        }
    }

    private static boolean isJson(HttpServletRequest request) {
        String contentType = request.getContentType();
        if (contentType == null) {
            return false;
        }
        String lower = contentType.toLowerCase(Locale.ROOT);
        return lower.startsWith("application/json") || lower.contains("+json");
    }

    private static boolean isBlank(String value) {
        return value == null || value.isBlank();
    }

    private static String sha256(String value) {
        try {
            MessageDigest digest = MessageDigest.getInstance("SHA-256");
            return HexFormat.of().formatHex(digest.digest(value.getBytes(StandardCharsets.UTF_8)));
        } catch (NoSuchAlgorithmException ex) {
            throw new IllegalStateException("SHA-256 不可用", ex);
        }
    }

    private static ResponseEntity<Resource> oauthError(HttpStatus status, String error, String description) {
        Map<String, Object> body = new LinkedHashMap<>();
        body.put("error", error);
        if (description != null && !description.isBlank()) {
            body.put("error_description", description);
        }
        return raw(status, JsonUtils.toJson(body));
    }

    private static ResponseEntity<Resource> raw(HttpStatus status, String json) {
        byte[] bytes = json == null ? new byte[0] : json.getBytes(StandardCharsets.UTF_8);
        return ResponseEntity.status(status)
                .contentType(MediaType.APPLICATION_JSON)
                .header(HttpHeaders.CACHE_CONTROL, "no-store")
                .header(HttpHeaders.PRAGMA, "no-cache")
                .body(new ByteArrayResource(bytes));
    }
}
