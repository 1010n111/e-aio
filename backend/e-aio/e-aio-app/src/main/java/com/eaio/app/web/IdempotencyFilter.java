package com.eaio.app.web;

import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.util.Set;

import com.eaio.common.api.ErrorCode;
import com.eaio.common.api.IdempotencyStore;
import com.eaio.common.api.ProtocolEndpointPaths;
import com.eaio.common.api.Result;
import com.eaio.common.exception.IdempotencyUnavailableException;
import com.eaio.common.exception.JsonException;
import com.eaio.common.json.JsonUtils;
import com.eaio.common.redis.RedisKeys;
import jakarta.servlet.FilterChain;
import jakarta.servlet.ServletException;
import jakarta.servlet.http.HttpServletRequest;
import jakarta.servlet.http.HttpServletResponse;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.core.Ordered;
import org.springframework.core.annotation.Order;
import org.springframework.web.filter.OncePerRequestFilter;
import org.springframework.web.util.ContentCachingResponseWrapper;

@Order(Ordered.HIGHEST_PRECEDENCE + 20)
public class IdempotencyFilter extends OncePerRequestFilter {

    public static final String KEY_HEADER = "Idempotency-Key";

    public static final String KEY_HEADER_ALIAS = "X-Idempotency-Key";

    public static final int MAX_KEY_LENGTH = 200;

    private static final String[] READ_ACTION_PREFIXES = {"Get", "List", "Download", "Diff", "Tree", "Enums",
            "Report", "Detect"};

    private static final Set<String> SELF_IDEMPOTENT_ACTIONS = Set.of("Upload", "UploadChunk", "MergeChunks");

    private static final Set<String> KEYLESS_ACTIONS = Set.of("SsoExchange");

    private static final Logger log = LoggerFactory.getLogger(IdempotencyFilter.class);

    private final IdempotencyStore store;
    private final String environment;
    private final ResponseWriter responseWriter;

    public IdempotencyFilter(IdempotencyStore store, String environment, ResponseWriter responseWriter) {
        this.store = store;
        this.environment = environment;
        this.responseWriter = responseWriter;
    }

    @Override
    protected boolean shouldNotFilter(HttpServletRequest request) {
        return !"POST".equalsIgnoreCase(request.getMethod())
                || ProtocolEndpointPaths.isSaml2Path(ProtocolEndpointPaths.withinContext(
                        request.getRequestURI(), request.getContextPath()));
    }

    @Override
    protected void doFilterInternal(HttpServletRequest request, HttpServletResponse response, FilterChain chain)
            throws ServletException, IOException {
        String key = keyOf(request);
        if (key == null) {
            if (isKeylessAction(request.getRequestURI())) {
                chain.doFilter(request, response);
                return;
            }
            log.warn("写请求缺少 {} 请求头，拒绝执行：uri={}（调用方应在用户动作发生时生成一次幂等键）",
                    KEY_HEADER, request.getRequestURI());
            responseWriter.write(response, ErrorCode.PARAM_MISSING);
            return;
        }

        String placeholder = placeholderOf(request.getRequestURI(), key);

        boolean acquired;
        try {
            acquired = store.acquire(placeholder);
        } catch (IdempotencyUnavailableException e) {
            log.error("幂等校验不可用，拒绝执行：uri={} reason={}", request.getRequestURI(), e.getMessage());
            responseWriter.write(response, ErrorCode.IDEMPOTENCY_UNAVAILABLE);
            return;
        }

        if (!acquired) {
            log.warn("重复提交被拦截：uri={}", request.getRequestURI());
            responseWriter.write(response, ErrorCode.IDEMPOTENT_REPLAY);
            return;
        }

        ContentCachingResponseWrapper cached = new ContentCachingResponseWrapper(response);
        boolean failed;
        try {
            chain.doFilter(request, cached);
            failed = !successful(cached);
        } catch (ServletException | IOException | RuntimeException e) {
            release(placeholder, request);
            try {
                cached.copyBodyToResponse();
            } catch (IOException copyFailure) {
                e.addSuppressed(copyFailure);
            }
            throw e;
        }
        cached.copyBodyToResponse();

        if (failed) {
            release(placeholder, request);
        } else {
            store.complete(placeholder);
        }
    }

    private static boolean successful(ContentCachingResponseWrapper response) {
        if (response.getStatus() >= HttpServletResponse.SC_BAD_REQUEST) {
            return false;
        }
        byte[] body = response.getContentAsByteArray();
        if (body.length == 0) {
            return true;
        }
        try {
            Result<?> result = JsonUtils.fromJson(new String(body, StandardCharsets.UTF_8), Result.class);
            return result != null && result.successful();
        } catch (JsonException e) {
            log.warn("响应体不是统一返回体，幂等结果按 HTTP 状态码判定：status={}", response.getStatus());
            return true;
        }
    }

    String placeholderOf(String uri, String key) {
        return RedisKeys.idempotency(environment, uri, key);
    }

    static boolean isKeylessAction(String uri) {
        String action = uri.substring(uri.lastIndexOf('/') + 1);
        for (String prefix : READ_ACTION_PREFIXES) {
            if (action.startsWith(prefix)) {
                return true;
            }
        }
        return KEYLESS_ACTIONS.contains(action) || (SELF_IDEMPOTENT_ACTIONS.contains(action) && uri.contains("/file/"));
    }

    private void release(String placeholder, HttpServletRequest request) {
        try {
            store.release(placeholder);
        } catch (IdempotencyUnavailableException e) {
            log.error("释放幂等占位失败（占位将保留到 TTL 到期）：uri={}", request.getRequestURI(), e);
        }
    }

    private static String keyOf(HttpServletRequest request) {
        String key = request.getHeader(KEY_HEADER);
        if (key == null || key.isBlank()) {
            key = request.getHeader(KEY_HEADER_ALIAS);
        }
        if (key == null || key.isBlank() || key.length() > MAX_KEY_LENGTH) {
            return null;
        }
        return key;
    }

    @FunctionalInterface
    public interface ResponseWriter {
        void write(HttpServletResponse response, ErrorCode errorCode) throws IOException;
    }
}
