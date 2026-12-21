package com.eaio.audit.infrastructure.web;

import com.eaio.audit.api.AuditAction;
import com.eaio.audit.api.AuditApi;
import com.eaio.audit.api.AuditResult;
import com.eaio.audit.api.AuditSource;
import com.eaio.audit.api.dto.AuditEventCmd;
import com.eaio.audit.application.AuditAsyncWriter;
import com.eaio.audit.config.AuditProperties;
import com.eaio.iam.api.TenantCtxProvider;
import com.eaio.iam.api.dto.TenantContext;
import jakarta.servlet.http.HttpServletRequest;
import jakarta.servlet.http.HttpServletResponse;
import java.time.Instant;
import java.util.Optional;
import java.util.UUID;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.slf4j.MDC;
import org.springframework.beans.factory.ObjectProvider;
import org.springframework.boot.autoconfigure.condition.ConditionalOnProperty;
import org.springframework.stereotype.Component;
import org.springframework.util.AntPathMatcher;
import org.springframework.web.servlet.HandlerInterceptor;

@Component
@ConditionalOnProperty(name = "spring.datasource.url")
public class AuditWebInterceptor implements HandlerInterceptor {
    private static final Logger log = LoggerFactory.getLogger(AuditWebInterceptor.class);
    private static final String START_ATTR = AuditWebInterceptor.class.getName() + ".start";
    private static final String ANNOTATED = "audit.annotated";
    private static final AntPathMatcher MATCHER = new AntPathMatcher();

    private final ObjectProvider<TenantCtxProvider> tenantCtxProvider;
    private final AuditApi auditApi;
    private final AuditAsyncWriter asyncWriter;
    private final AuditProperties properties;

    public AuditWebInterceptor(ObjectProvider<TenantCtxProvider> tenantCtxProvider, AuditApi auditApi,
            AuditAsyncWriter asyncWriter, AuditProperties properties) {
        this.tenantCtxProvider = tenantCtxProvider;
        this.auditApi = auditApi;
        this.asyncWriter = asyncWriter;
        this.properties = properties;
    }

    @Override
    public boolean preHandle(HttpServletRequest request, HttpServletResponse response, Object handler) {
        request.setAttribute(START_ATTR, System.nanoTime());
        return true;
    }

    @Override
    public void afterCompletion(HttpServletRequest request, HttpServletResponse response, Object handler,
            Exception ex) {
        boolean annotated = "1".equals(MDC.get(ANNOTATED));
        MDC.remove(ANNOTATED);
        if (annotated) {
            return;
        }
        String uri = normalizePath(request);
        if (isWhitelisted(uri)) {
            return;
        }
        AuditAction action = actionFor(uri);
        if (action == AuditAction.READ && !matchesReadPath(uri)) {
            return;
        }
        if (action == null) {
            return;
        }
        try {
            long started = request.getAttribute(START_ATTR) instanceof Long l ? l : System.nanoTime();
            int durationMs = (int) Math.max(0L, (System.nanoTime() - started) / 1_000_000L);
            int status = response.getStatus();
            AuditResult result = status >= 400 || ex != null ? AuditResult.FAILURE : AuditResult.SUCCESS;
            TenantContext ctx = currentTenant();
            boolean strong = action == AuditAction.EXPORT || action == AuditAction.GRANT
                    || action == AuditAction.REVOKE;
            AuditEventCmd cmd = new AuditEventCmd(
                    UUID.randomUUID(), null, Instant.now(),
                    ctx == null ? 0L : ctx.userId(),
                    ctx == null ? "SYSTEM" : ctx.username(),
                    ctx == null ? null : ctx.orgId(),
                    moduleOf(uri), action, null, null,
                    request.getMethod() + " " + uri + " -> " + status,
                    null, null, result, null,
                    clientIp(request), request.getHeader("User-Agent"),
                    MDC.get("traceId"), truncate(uri),
                    durationMs, request.getHeader("Idempotency-Key"),
                    strong ? AuditSource.SYNC : AuditSource.ASYNC);
            if (strong) {
                auditApi.record(cmd);
            } else {
                asyncWriter.write(cmd);
            }
        } catch (RuntimeException ex2) {
            log.error("L2 审计采集失败 uri={}", uri, ex2);
        }
    }

    static String normalizePath(HttpServletRequest request) {
        String uri = request.getRequestURI();
        if (uri == null || uri.isBlank()) {
            return "/";
        }
        String context = request.getContextPath();
        if (context != null && !context.isEmpty() && uri.startsWith(context)) {
            uri = uri.substring(context.length());
        }
        return uri.startsWith("/") ? uri : "/" + uri;
    }

    static boolean isWhitelisted(String uri) {
        if ("/error".equals(uri) || uri.startsWith("/error/") || uri.startsWith("/actuator/")
                || "/actuator".equals(uri) || uri.startsWith("/auth/captcha/")) {
            return true;
        }
        if ("/audit".equals(uri) || uri.startsWith("/audit/")) {
            return true;
        }
        String lower = uri.toLowerCase();
        return lower.endsWith(".js") || lower.endsWith(".css") || lower.endsWith(".map")
                || lower.endsWith(".png") || lower.endsWith(".jpg") || lower.endsWith(".svg")
                || lower.endsWith(".ico") || lower.endsWith(".woff") || lower.endsWith(".woff2")
                || "/favicon.ico".equals(lower);
    }

    static AuditAction actionFor(String uri) {
        String segment = lastSegment(uri);
        return switch (segment) {
            case "Add" -> AuditAction.CREATE;
            case "Up", "Submit", "Approve", "Reject" -> AuditAction.UPDATE;
            case "Del" -> AuditAction.DELETE;
            case "Export", "Download" -> AuditAction.EXPORT;
            case "Grant", "Assign" -> AuditAction.GRANT;
            case "Revoke" -> AuditAction.REVOKE;
            case "Get", "GetPage" -> AuditAction.READ;
            default -> null;
        };
    }

    private boolean matchesReadPath(String uri) {
        if (properties == null || properties.getCapture() == null
                || properties.getCapture().getReadPaths() == null) {
            return false;
        }
        for (String pattern : properties.getCapture().getReadPaths()) {
            if (pattern != null && !pattern.isBlank() && MATCHER.match(pattern, uri)) {
                return true;
            }
        }
        return false;
    }

    private static String lastSegment(String uri) {
        String path = uri.endsWith("/") ? uri.substring(0, uri.length() - 1) : uri;
        int slash = path.lastIndexOf('/');
        return slash < 0 ? path : path.substring(slash + 1);
    }

    private static String moduleOf(String uri) {
        String path = uri.startsWith("/") ? uri.substring(1) : uri;
        int slash = path.indexOf('/');
        String module = slash < 0 ? path : path.substring(0, slash);
        return module.isBlank() ? "web" : module;
    }

    private TenantContext currentTenant() {
        TenantCtxProvider provider = tenantCtxProvider == null ? null : tenantCtxProvider.getIfAvailable();
        if (provider == null) {
            return null;
        }
        try {
            Optional<TenantContext> ctx = provider.current();
            return ctx == null ? null : ctx.orElse(null);
        } catch (RuntimeException ex) {
            return null;
        }
    }

    private static String clientIp(HttpServletRequest request) {
        String forwarded = request.getHeader("X-Forwarded-For");
        if (forwarded != null && !forwarded.isBlank()) {
            int comma = forwarded.indexOf(',');
            return (comma > 0 ? forwarded.substring(0, comma) : forwarded).trim();
        }
        return request.getRemoteAddr();
    }

    private static String truncate(String uri) {
        return uri.length() <= 256 ? uri : uri.substring(0, 256);
    }
}
