package com.eaio.iam.infrastructure.web;

import com.baomidou.mybatisplus.core.conditions.query.LambdaQueryWrapper;
import com.baomidou.mybatisplus.core.conditions.update.LambdaUpdateWrapper;
import com.eaio.common.exception.BusinessException;
import com.eaio.common.json.JsonUtils;
import com.eaio.common.redis.RedisKit;
import com.eaio.iam.api.AuthnApi;
import com.eaio.iam.api.dto.OAuth2AuthorizeQuery;
import com.eaio.iam.api.dto.OAuth2IntrospectCmd;
import com.eaio.iam.api.dto.OAuth2TokenCmd;
import com.eaio.iam.api.dto.RefreshCmd;
import com.eaio.iam.api.dto.TokenDTO;
import com.eaio.iam.application.context.TenantContextHolder;
import com.eaio.iam.infrastructure.persistence.entity.AuthRefreshToken;
import com.eaio.iam.infrastructure.persistence.entity.AuthSession;
import com.eaio.iam.infrastructure.persistence.mapper.AuthRefreshTokenMapper;
import com.eaio.iam.infrastructure.persistence.mapper.AuthSessionMapper;
import com.eaio.iam.infrastructure.security.JwtService;
import jakarta.servlet.http.HttpServletRequest;
import org.springframework.beans.factory.ObjectProvider;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.boot.autoconfigure.condition.ConditionalOnProperty;
import org.springframework.core.io.ByteArrayResource;
import org.springframework.core.io.Resource;
import org.springframework.http.HttpHeaders;
import org.springframework.http.HttpStatus;
import org.springframework.http.MediaType;
import org.springframework.http.ResponseEntity;
import org.springframework.security.core.Authentication;
import org.springframework.security.core.context.SecurityContextHolder;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestMethod;
import org.springframework.web.bind.annotation.RestController;
import org.springframework.web.util.UriComponentsBuilder;

import java.io.IOException;
import java.net.URI;
import java.nio.charset.StandardCharsets;
import java.security.MessageDigest;
import java.time.Duration;
import java.time.Instant;
import java.util.Arrays;
import java.util.Base64;
import java.util.HexFormat;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Set;
import java.util.concurrent.ConcurrentHashMap;
import java.util.stream.Collectors;

@RestController
@RequestMapping("/oauth2")
@ConditionalOnProperty(name = "spring.datasource.url")
public class OAuth2Controller {

    private static final Duration CODE_TTL = Duration.ofMinutes(5);

    private final AuthnApi authnApi;
    private final JwtService jwtService;
    private final AuthSessionMapper sessionMapper;
    private final AuthRefreshTokenMapper refreshTokenMapper;
    private final ObjectProvider<RedisKit> redisProvider;
    private final Set<String> publicClients;
    private final List<String> redirectPrefixes;
    private final Map<String, AuthorizationCode> localCodes = new ConcurrentHashMap<>();

    public OAuth2Controller(AuthnApi authnApi, JwtService jwtService,
                            AuthSessionMapper sessionMapper, AuthRefreshTokenMapper refreshTokenMapper,
                            ObjectProvider<RedisKit> redisProvider,
                            @Value("${eaio.iam.oauth2.public-clients:e-aio-web,eaio-web,web}") String clients,
                            @Value("${eaio.iam.oauth2.redirect-uri-prefixes:"
                            + "http://localhost:5173,http://127.0.0.1:5173,"
                            + "https://localhost:5173,http://localhost:3080,"
                            + "http://127.0.0.1:3080}") String redirects) {
        this.authnApi = authnApi;
        this.jwtService = jwtService;
        this.sessionMapper = sessionMapper;
        this.refreshTokenMapper = refreshTokenMapper;
        this.redisProvider = redisProvider;
        this.publicClients = Arrays.stream(clients.split(",")).map(String::trim)
                .filter(s -> !s.isEmpty()).collect(Collectors.toUnmodifiableSet());
        this.redirectPrefixes = Arrays.stream(redirects.split(",")).map(String::trim)
                .filter(s -> !s.isEmpty()).toList();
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
            case "client_credentials" -> handleClientCredentials(cmd, request);
            case "authorization_code" -> handleAuthorizationCode(cmd);
            default -> oauthError(HttpStatus.BAD_REQUEST, "unsupported_grant_type",
                    "不支持的 grant_type: " + cmd.grantType());
        };
    }

    @GetMapping("/jwks")
    public ResponseEntity<Resource> jwks() {
        ResponseEntity.BodyBuilder builder = ResponseEntity.ok()
                .contentType(MediaType.APPLICATION_JSON)
                .header(HttpHeaders.CACHE_CONTROL, "public, max-age=300");
        return builder.body(new ByteArrayResource(
                JsonUtils.toJson(jwtService.jwks()).getBytes(StandardCharsets.UTF_8)));
    }

    @GetMapping({"/.well-known/openid-configuration", "/.well-known/oauth-authorization-server"})
    public ResponseEntity<Resource> discovery(HttpServletRequest request) {
        String base = jwtService.issuer().endsWith("/")
                ? jwtService.issuer().substring(0, jwtService.issuer().length() - 1)
                : jwtService.issuer();
        String prefix = base + (request.getContextPath() == null ? "" : request.getContextPath());
        Map<String, Object> body = new LinkedHashMap<>();
        body.put("issuer", jwtService.issuer());
        body.put("authorization_endpoint", prefix + "/oauth2/authorize");
        body.put("token_endpoint", prefix + "/oauth2/token");
        body.put("jwks_uri", prefix + "/oauth2/jwks");
        body.put("revocation_endpoint", prefix + "/oauth2/revoke");
        body.put("introspection_endpoint", prefix + "/oauth2/introspect");
        body.put("response_types_supported", List.of("code"));
        body.put("grant_types_supported", List.of("authorization_code", "refresh_token", "client_credentials"));
        body.put("subject_types_supported", List.of("public"));
        body.put("id_token_signing_alg_values_supported", List.of("RS256"));
        body.put("code_challenge_methods_supported", List.of("S256"));
        body.put("scopes_supported", List.of("openid", "profile"));
        return ResponseEntity.ok().contentType(MediaType.APPLICATION_JSON)
                .header(HttpHeaders.CACHE_CONTROL, "public, max-age=300")
                .body(new ByteArrayResource(JsonUtils.toJson(body).getBytes(StandardCharsets.UTF_8)));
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
        String[] client = resolveClientCredentials(request, cmd.clientId(), cmd.clientSecret());
        if (!authnApi.validateClient(client[0], client[1])) {
            return oauthError(HttpStatus.UNAUTHORIZED, "invalid_client", "客户端认证失败");
        }
        Map<String, Object> info = introspectToken(cmd.token().trim());
        return raw(HttpStatus.OK, JsonUtils.toJson(info));
    }

    @PostMapping("/revoke")
    public ResponseEntity<Resource> revoke(HttpServletRequest request) {
        String token;
        String clientId = request.getParameter("client_id");
        String clientSecret = request.getParameter("client_secret");
        try {
            if (isJson(request)) {
                String body = readBody(request);
                token = null;
                if (!body.isBlank()) {
                    Map<String, Object> map = JsonUtils.toMap(body);
                    Object value = map == null ? null : map.get("token");
                    token = value == null ? null : String.valueOf(value);
                    clientId = map == null || map.get("client_id") == null ? clientId : String.valueOf(map.get("client_id"));
                    clientSecret = map == null || map.get("client_secret") == null
                            ? clientSecret : String.valueOf(map.get("client_secret"));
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
        String[] client = resolveClientCredentials(request, clientId, clientSecret);
        if (!authnApi.validateClient(client[0], client[1])) {
            return oauthError(HttpStatus.UNAUTHORIZED, "invalid_client", "客户端认证失败");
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
        if (!publicClients.contains(query.clientId()) || !allowedRedirect(query.redirectUri())) {
            return oauthError(HttpStatus.BAD_REQUEST, "unauthorized_client",
                    "client_id 或 redirect_uri 未注册");
        }
        if (!"code".equals(query.responseType())) {
            return oauthError(HttpStatus.BAD_REQUEST, "unsupported_response_type",
                    "仅支持 response_type=code");
        }
        if (isBlank(query.codeChallenge()) || !"S256".equals(query.codeChallengeMethod())) {
            return oauthError(HttpStatus.BAD_REQUEST, "invalid_request",
                    "PKCE code_challenge_method=S256 必填");
        }
        Authentication authentication = SecurityContextHolder.getContext().getAuthentication();
        if (authentication == null || !(authentication.getPrincipal() instanceof Long userId)) {
            return oauthError(HttpStatus.UNAUTHORIZED, "login_required", "需要登录会话");
        }
        Long orgId = TenantContextHolder.get() == null ? null : TenantContextHolder.get().orgId();
        String code = randomToken();
        AuthorizationCode authorizationCode = new AuthorizationCode(userId, orgId, query.clientId(),
                query.redirectUri(), query.codeChallenge(),
                isBlank(query.scope()) ? "openid profile" : query.scope(),
                Instant.now().plus(CODE_TTL));
        storeCode(code, authorizationCode);
        UriComponentsBuilder location = UriComponentsBuilder.fromUriString(query.redirectUri())
                .queryParam("code", code);
        if (!isBlank(query.state())) {
            location.queryParam("state", query.state());
        }
        URI uri = location.build().encode().toUri();
        return ResponseEntity.status(HttpStatus.FOUND)
                .header(HttpHeaders.LOCATION, uri.toString())
                .body(new ByteArrayResource(new byte[0]));
    }

    private boolean allowedRedirect(String redirectUri) {
        try {
            URI uri = URI.create(redirectUri);
            if (!uri.isAbsolute() || uri.getHost() == null || uri.getUserInfo() != null
                    || uri.getFragment() != null) {
                return false;
            }
            for (String prefix : redirectPrefixes) {
                URI allowed = URI.create(prefix);
                if (allowed.getScheme().equalsIgnoreCase(uri.getScheme())
                        && allowed.getHost().equalsIgnoreCase(uri.getHost())
                        && effectivePort(allowed) == effectivePort(uri)
                        && (allowed.getPath() == null || allowed.getPath().isEmpty()
                        || uri.getPath().equals(allowed.getPath())
                        || uri.getPath().startsWith(allowed.getPath() + "/"))
                        && uri.getRawQuery() == null) {
                    return true;
                }
            }
            return false;
        } catch (Exception ex) {
            return false;
        }
    }

    private static int effectivePort(URI uri) {
        if (uri.getPort() > 0) {
            return uri.getPort();
        }
        return "https".equalsIgnoreCase(uri.getScheme()) ? 443 : 80;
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
            return tokenResponse(token, "openid profile");
        } catch (BusinessException ex) {
            return oauthError(HttpStatus.BAD_REQUEST, "invalid_grant", ex.getMessage());
        }
    }

    private ResponseEntity<Resource> handleClientCredentials(OAuth2TokenCmd cmd, HttpServletRequest request) {
        String[] client = resolveClientCredentials(request, cmd.clientId(), cmd.clientSecret());
        String clientId = client[0];
        String clientSecret = client[1];
        if (isBlank(clientId) || isBlank(clientSecret)) {
            return oauthError(HttpStatus.BAD_REQUEST, "invalid_request", "缺少 client_id 或 client_secret");
        }
        try {
            TokenDTO token = authnApi.clientCredentials(clientId, clientSecret);
            return tokenResponse(token, "openid profile");
        } catch (BusinessException ex) {
            return oauthError(HttpStatus.UNAUTHORIZED, "invalid_client", ex.getMessage());
        }
    }

    private static String[] resolveClientCredentials(HttpServletRequest request, String clientId,
                                                     String clientSecret) {
        if ((isBlank(clientId) || isBlank(clientSecret)) && request != null) {
            String header = request.getHeader("Authorization");
            if (header != null && header.regionMatches(true, 0, "Basic ", 0, 6)) {
                try {
                    String decoded = new String(Base64.getDecoder().decode(header.substring(6).trim()),
                            StandardCharsets.UTF_8);
                    int colon = decoded.indexOf(':');
                    if (colon > 0) {
                        clientId = java.net.URLDecoder.decode(decoded.substring(0, colon), StandardCharsets.UTF_8);
                        clientSecret = java.net.URLDecoder.decode(decoded.substring(colon + 1), StandardCharsets.UTF_8);
                    }
                } catch (Exception ignored) {
                    return new String[]{null, null};
                }
            }
        }
        return new String[]{clientId, clientSecret};
    }

    private ResponseEntity<Resource> handleAuthorizationCode(OAuth2TokenCmd cmd) {
        if (isBlank(cmd.code()) || isBlank(cmd.clientId()) || isBlank(cmd.redirectUri())) {
            return oauthError(HttpStatus.BAD_REQUEST, "invalid_request",
                    "缺少 code、client_id 或 redirect_uri");
        }
        if (isBlank(cmd.codeVerifier())) {
            return oauthError(HttpStatus.BAD_REQUEST, "invalid_request", "缺少 code_verifier");
        }
        AuthorizationCode code = peekCode(cmd.code().trim());
        if (code == null || !code.expiresAt().isAfter(Instant.now())
                || !code.clientId().equals(cmd.clientId())
                || !code.redirectUri().equals(cmd.redirectUri())) {
            return oauthError(HttpStatus.BAD_REQUEST, "invalid_grant", "授权码无效或已过期");
        }
        String computed;
        try {
            computed = Base64.getUrlEncoder().withoutPadding().encodeToString(
                    MessageDigest.getInstance("SHA-256").digest(
                            cmd.codeVerifier().getBytes(StandardCharsets.US_ASCII)));
        } catch (Exception ex) {
            return oauthError(HttpStatus.BAD_REQUEST, "invalid_request", "code_verifier 校验失败");
        }
        if (!computed.equals(code.codeChallenge())) {
            return oauthError(HttpStatus.BAD_REQUEST, "invalid_grant", "code_verifier 不匹配");
        }
        AuthorizationCode consumed = takeCode(cmd.code().trim());
        if (consumed == null) {
            return oauthError(HttpStatus.BAD_REQUEST, "invalid_grant", "授权码已被使用");
        }
        try {
            TokenDTO token = authnApi.issueOAuth2Code(code.userId(), code.orgId(), code.scope());
            return tokenResponse(token, code.scope());
        } catch (BusinessException ex) {
            return oauthError(HttpStatus.BAD_REQUEST, "invalid_grant", ex.getMessage());
        }
    }

    private ResponseEntity<Resource> tokenResponse(TokenDTO token, String scope) {
        Map<String, Object> body = new LinkedHashMap<>();
        body.put("access_token", token.accessToken());
        body.put("token_type", token.tokenType() == null ? "Bearer" : token.tokenType());
        body.put("expires_in", token.expiresIn());
        if (token.refreshToken() != null) {
            body.put("refresh_token", token.refreshToken());
        }
        body.put("scope", scope == null || scope.isBlank() ? "openid profile" : scope);
        return raw(HttpStatus.OK, JsonUtils.toJson(body));
    }

    private void storeCode(String code, AuthorizationCode value) {
        RedisKit redis = redisProvider.getIfAvailable();
        if (redis != null) {
            try {
                redis.set("eaio:iam:oauth2:code:" + code, value, CODE_TTL);
                return;
            } catch (RuntimeException ignored) {
                // fallback to local code storage when Redis is unavailable
            }
        }
        localCodes.put(code, value);
    }

    private AuthorizationCode peekCode(String code) {
        RedisKit redis = redisProvider.getIfAvailable();
        if (redis != null) {
            try {
                AuthorizationCode stored = redis.get("eaio:iam:oauth2:code:" + code, AuthorizationCode.class);
                if (stored != null) {
                    return stored;
                }
            } catch (RuntimeException ignored) {
                // fall back to local storage
            }
        }
        return localCodes.get(code);
    }

    private AuthorizationCode takeCode(String code) {
        RedisKit redis = redisProvider.getIfAvailable();
        if (redis != null) {
            try {
                AuthorizationCode stored = redis.get("eaio:iam:oauth2:code:" + code, AuthorizationCode.class);
                redis.delete("eaio:iam:oauth2:code:" + code);
                if (stored != null) {
                    return stored;
                }
            } catch (RuntimeException ignored) {
                // fall back to local storage
            }
        }
        return localCodes.remove(code);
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
                    info.put("active", true);
                    info.put("sub", String.valueOf(claims.userId()));
                    info.put("token_type", "Bearer");
                    info.put("iss", claims.issuer() == null ? jwtService.issuer() : claims.issuer());
                    info.put("scope", claims.scope());
                    info.put("sid", claims.sessionId());
                    info.put("jti", claims.jwtId());
                    if (claims.orgId() != null) {
                        info.put("org_id", claims.orgId());
                    }
                    if (claims.issuedAt() > 0) {
                        info.put("iat", claims.issuedAt());
                    }
                    if (claims.expiresAt() > 0) {
                        info.put("exp", claims.expiresAt());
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
                info.put("iss", jwtService.issuer());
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
                return null;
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
                request.getParameter("redirect_uri"),
                request.getParameter("code_verifier"));
    }

    private OAuth2IntrospectCmd readIntrospectCmd(HttpServletRequest request) {
        if (isJson(request)) {
            String body = readBody(request);
            if (body.isBlank()) {
                return null;
            }
            return JsonUtils.fromJson(body, OAuth2IntrospectCmd.class);
        }
        return new OAuth2IntrospectCmd(
                request.getParameter("token"),
                request.getParameter("token_type_hint"),
                request.getParameter("client_id"),
                request.getParameter("client_secret"));
    }

    private static boolean isJson(HttpServletRequest request) {
        String contentType = request.getContentType();
        return contentType != null && contentType.toLowerCase(Locale.ROOT).contains("application/json");
    }

    private static String readBody(HttpServletRequest request) {
        try {
            return new String(request.getInputStream().readAllBytes(), StandardCharsets.UTF_8);
        } catch (IOException ex) {
            throw new IllegalStateException("读取请求体失败", ex);
        }
    }

    private static ResponseEntity<Resource> oauthError(HttpStatus status, String error, String description) {
        Map<String, Object> body = new LinkedHashMap<>();
        body.put("error", error);
        if (!isBlank(description)) {
            body.put("error_description", description);
        }
        return raw(status, JsonUtils.toJson(body));
    }

    private static ResponseEntity<Resource> raw(HttpStatus status, String json) {
        return ResponseEntity.status(status)
                .contentType(MediaType.APPLICATION_JSON)
                .header(HttpHeaders.CACHE_CONTROL, "no-store")
                .header(HttpHeaders.PRAGMA, "no-cache")
                .body(new ByteArrayResource(json.getBytes(StandardCharsets.UTF_8)));
    }

    private static boolean isBlank(String value) {
        return value == null || value.isBlank();
    }

    private static String sha256(String value) {
        try {
            return HexFormat.of().formatHex(MessageDigest.getInstance("SHA-256")
                    .digest(value.getBytes(StandardCharsets.UTF_8)));
        } catch (Exception ex) {
            throw new IllegalStateException("SHA-256 不可用", ex);
        }
    }

    private static String randomToken() {
        byte[] bytes = new byte[32];
        new java.security.SecureRandom().nextBytes(bytes);
        return Base64.getUrlEncoder().withoutPadding().encodeToString(bytes);
    }

    private record AuthorizationCode(long userId, Long orgId, String clientId, String redirectUri,
                                     String codeChallenge, String scope, Instant expiresAt) {
    }
}
