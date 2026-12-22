package com.eaio.audit.application;

import com.eaio.audit.api.AuditAction;
import com.eaio.audit.api.AuditLog;
import com.eaio.audit.api.AuditMode;
import com.eaio.audit.api.AuditResult;
import com.eaio.audit.api.AuditSnapshotProvider;
import com.eaio.audit.api.AuditSource;
import com.eaio.audit.api.dto.AuditEventCmd;
import com.eaio.common.api.Result;
import com.eaio.common.exception.BusinessException;
import com.eaio.iam.api.TenantCtxProvider;
import com.eaio.iam.api.dto.TenantContext;
import jakarta.servlet.http.HttpServletRequest;
import java.lang.reflect.Method;
import java.time.Instant;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.UUID;
import org.aspectj.lang.ProceedingJoinPoint;
import org.aspectj.lang.annotation.Around;
import org.aspectj.lang.annotation.Aspect;
import org.aspectj.lang.reflect.MethodSignature;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.slf4j.MDC;
import org.springframework.beans.factory.ObjectProvider;
import org.springframework.boot.autoconfigure.condition.ConditionalOnProperty;
import org.springframework.core.DefaultParameterNameDiscoverer;
import org.springframework.core.annotation.Order;
import org.springframework.expression.EvaluationContext;
import org.springframework.expression.ExpressionParser;
import org.springframework.expression.spel.standard.SpelExpressionParser;
import org.springframework.expression.spel.support.StandardEvaluationContext;
import org.springframework.stereotype.Component;
import org.springframework.transaction.support.TransactionSynchronization;
import org.springframework.transaction.support.TransactionSynchronizationManager;
import org.springframework.transaction.support.TransactionOperations;
import org.springframework.web.context.request.RequestContextHolder;
import org.springframework.web.context.request.ServletRequestAttributes;

@Aspect
@Component
@Order(0)
@ConditionalOnProperty(name = "spring.datasource.url")
public class AuditAspect {
    private static final Logger log = LoggerFactory.getLogger(AuditAspect.class);
    private static final ExpressionParser PARSER = new SpelExpressionParser();
    private static final DefaultParameterNameDiscoverer NAMES = new DefaultParameterNameDiscoverer();
    private static final String ANNOTATED = "audit.annotated";

    private final AuditRecordGateway gateway;
    private final AuditAsyncWriter asyncWriter;
    private final ObjectProvider<AuditSnapshotProvider> snapshotProviders;
    private final ObjectProvider<TenantCtxProvider> tenantCtxProvider;
    private final TransactionOperations transactions;

    public AuditAspect(AuditRecordGateway gateway, AuditAsyncWriter asyncWriter,
            ObjectProvider<AuditSnapshotProvider> snapshotProviders,
            ObjectProvider<TenantCtxProvider> tenantCtxProvider, TransactionOperations transactions) {
        this.gateway = gateway;
        this.asyncWriter = asyncWriter;
        this.snapshotProviders = snapshotProviders;
        this.tenantCtxProvider = tenantCtxProvider;
        this.transactions = transactions;
    }

    @Around("@annotation(auditLog)")
    public Object around(ProceedingJoinPoint pjp, AuditLog auditLog) throws Throwable {
        UUID uid = UUID.randomUUID();
        Instant occurredAt = Instant.now();
        MethodSignature signature = (MethodSignature) pjp.getSignature();
        Method method = signature.getMethod();
        Object[] args = pjp.getArgs();
        String objectId = null;
        String summary = null;
        Map<String, Object> before = null;
        AuditAction action = resolveAction(auditLog, method, args);
        try {
            objectId = evaluate(auditLog.objectId(), method, args, String.class);
            summary = evaluate(auditLog.summary(), method, args, String.class);
            if (auditLog.captureBefore()) {
                before = snapshot(auditLog.objectType(), objectId);
            }
        } catch (RuntimeException ex) {
            log.error("审计前置采集失败，已忽略", ex);
        }
        if (auditLog.mode() == AuditMode.STRONG) {
            return strong(uid, occurredAt, pjp, auditLog, method, args, action, objectId, summary, before);
        }
        try {
            Object result = pjp.proceed();
            String resolvedObjectId = resolveObjectIdAfter(auditLog, method, args, result, objectId);
            Map<String, Object> after = captureAfter(auditLog, resolvedObjectId);
            AuditResult auditResult = result instanceof Result<?> r && r.getCode() != 0
                    ? AuditResult.FAILURE : AuditResult.SUCCESS;
            Integer errorCode = result instanceof Result<?> r && r.getCode() != 0 ? r.getCode() : null;
            emit(uid, occurredAt, auditLog, action, resolvedObjectId, summary, before, after, auditResult,
                    errorCode);
            return result;
        } catch (Throwable t) {
            Integer errorCode = t instanceof BusinessException b ? b.getCode() : null;
            try {
                emit(uid, occurredAt, auditLog, action, objectId, summary, before, null,
                        AuditResult.FAILURE, errorCode);
            } catch (RuntimeException ex) {
                if (auditLog.mode() == AuditMode.STRONG) {
                    throw ex;
                }
                log.error("审计失败采集失败，已忽略", ex);
            }
            throw t;
        }
    }

    private Object strong(UUID uid, Instant occurredAt, ProceedingJoinPoint pjp, AuditLog auditLog,
            Method method, Object[] args, AuditAction action, String objectId, String summary,
            Map<String, Object> before) throws Throwable {
        try {
            return transactions.execute(status -> {
                Object result;
                try {
                    result = pjp.proceed();
                } catch (Throwable t) {
                    status.setRollbackOnly();
                    throw new InvocationFailed(t);
                }
                String resolvedObjectId = resolveObjectIdAfter(auditLog, method, args, result, objectId);
                Map<String, Object> after = captureAfter(auditLog, resolvedObjectId);
                AuditResult auditResult = result instanceof Result<?> r && r.getCode() != 0
                        ? AuditResult.FAILURE : AuditResult.SUCCESS;
                Integer errorCode = result instanceof Result<?> r && r.getCode() != 0 ? r.getCode() : null;
                emit(uid, occurredAt, auditLog, action, resolvedObjectId, summary, before, after, auditResult,
                        errorCode);
                return result;
            });
        } catch (InvocationFailed failure) {
            Throwable original = failure.getCause();
            Integer errorCode = original instanceof BusinessException b ? b.getCode() : null;
            try {
                transactions.executeWithoutResult(status -> emit(uid, occurredAt, auditLog, action, objectId,
                        summary, before, null, AuditResult.FAILURE, errorCode));
            } catch (RuntimeException ex) {
                log.error("强审计失败记录写入失败，已忽略", ex);
            }
            throw original;
        }
    }

    private Map<String, Object> captureAfter(AuditLog auditLog, String objectId) {
        try {
            return auditLog.captureAfter() ? snapshot(auditLog.objectType(), objectId) : null;
        } catch (RuntimeException ex) {
            log.error("审计后置采集失败，已忽略", ex);
            return null;
        }
    }

    private void emit(UUID uid, Instant occurredAt, AuditLog auditLog, AuditAction action, String objectId,
            String summary, Map<String, Object> before, Map<String, Object> after, AuditResult result,
            Integer errorCode) {
        TenantContext ctx = currentTenant();
        HttpServletRequest request = currentRequest();
        String resolvedSummary = summary == null || summary.isBlank()
                ? auditLog.module() + " " + action + " " + auditLog.objectType() : summary;
        AuditEventCmd cmd = new AuditEventCmd(uid, null, occurredAt,
                ctx == null ? 0L : ctx.userId(), ctx == null ? "SYSTEM" : ctx.username(),
                ctx == null ? null : ctx.orgId(), auditLog.module(), action,
                auditLog.objectType(), objectId, resolvedSummary, before, after, result, errorCode,
                request == null ? null : request.getRemoteAddr(),
                request == null ? null : request.getHeader("User-Agent"),
                MDC.get("traceId"), request == null ? null : request.getRequestURI(), null, null,
                auditLog.mode() == AuditMode.STRONG ? AuditSource.SYNC : AuditSource.ASYNC);
        if (auditLog.mode() == AuditMode.STRONG) {
            gateway.recordStrong(cmd);
        } else if (TransactionSynchronizationManager.isSynchronizationActive()) {
            TransactionSynchronizationManager.registerSynchronization(new TransactionSynchronization() {
                @Override
                public void afterCommit() {
                    try {
                        asyncWriter.write(cmd);
                    } catch (RuntimeException ex) {
                        log.error("异步审计入队失败，已忽略", ex);
                    }
                }
            });
        } else {
            asyncWriter.write(cmd);
        }
        MDC.put(ANNOTATED, "1");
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

    private static HttpServletRequest currentRequest() {
        if (RequestContextHolder.getRequestAttributes() instanceof ServletRequestAttributes attrs) {
            return attrs.getRequest();
        }
        return null;
    }

    private Map<String, Object> snapshot(String objectType, String objectId) {
        if (objectType == null || objectType.isBlank() || objectId == null || objectId.isBlank()) {
            return null;
        }
        List<AuditSnapshotProvider> providers = snapshotProviders == null ? List.of()
                : snapshotProviders.orderedStream().toList();
        for (AuditSnapshotProvider provider : providers) {
            if (objectType.equals(provider.objectType())) {
                Object value = provider.snapshot(objectId);
                return value == null ? null : toMap(value);
            }
        }
        return null;
    }

    @SuppressWarnings("unchecked")
    private static Map<String, Object> toMap(Object value) {
        if (value instanceof Map<?, ?> map) {
            Map<String, Object> result = new LinkedHashMap<>();
            map.forEach((k, v) -> result.put(String.valueOf(k), v));
            return result;
        }
        Map<String, Object> result = new LinkedHashMap<>();
        result.put("value", value);
        return result;
    }

    private static <T> T evaluate(String expression, Method method, Object[] args, Class<T> type) {
        return evaluate(expression, method, args, null, false, type);
    }

    private static <T> T evaluate(String expression, Method method, Object[] args, Object result,
            boolean includeResult, Class<T> type) {
        if (expression == null || expression.isBlank()) {
            return null;
        }
        EvaluationContext context = buildContext(method, args, result, includeResult);
        return PARSER.parseExpression(expression).getValue(context, type);
    }

    private static Object evaluateValue(String expression, Method method, Object[] args) {
        EvaluationContext context = buildContext(method, args, null, false);
        return PARSER.parseExpression(expression).getValue(context);
    }

    private static EvaluationContext buildContext(Method method, Object[] args, Object result,
            boolean includeResult) {
        EvaluationContext context = new StandardEvaluationContext();
        String[] names = NAMES.getParameterNames(method);
        if (args != null) {
            for (int i = 0; i < args.length; i++) {
                context.setVariable("p" + i, args[i]);
                context.setVariable("a" + i, args[i]);
                if (names != null && i < names.length) {
                    context.setVariable(names[i], args[i]);
                }
            }
        }
        if (includeResult) {
            context.setVariable("result", result);
        }
        return context;
    }

    private static AuditAction resolveAction(AuditLog auditLog, Method method, Object[] args) {
        String expression = auditLog.actionExpression();
        if (expression == null || expression.isBlank()) {
            return auditLog.action();
        }
        try {
            AuditAction resolved = toAction(evaluateValue(expression, method, args));
            return resolved == null ? auditLog.action() : resolved;
        } catch (RuntimeException ex) {
            log.warn("审计 actionExpression 求值失败，回退注解 action: {}", ex.getMessage());
            return auditLog.action();
        }
    }

    private static AuditAction toAction(Object value) {
        if (value == null) {
            return null;
        }
        if (value instanceof AuditAction auditAction) {
            return auditAction;
        }
        if (value instanceof Enum<?> enumValue) {
            return AuditAction.valueOf(enumValue.name());
        }
        if (value instanceof String text) {
            String normalized = text.trim();
            return normalized.isEmpty() ? null : AuditAction.valueOf(normalized);
        }
        throw new IllegalArgumentException("不支持的审计动作类型: " + value.getClass().getName());
    }

    private static String resolveObjectIdAfter(AuditLog auditLog, Method method, Object[] args, Object result,
            String current) {
        String expression = auditLog.objectIdAfter();
        if (expression == null || expression.isBlank()) {
            return current;
        }
        try {
            String resolved = evaluate(expression, method, args, result, true, String.class);
            return resolved == null || resolved.isBlank() ? current : resolved;
        } catch (RuntimeException ex) {
            log.error("审计后置 objectId 求值失败，回退前置 objectId", ex);
            return current;
        }
    }

    private static final class InvocationFailed extends RuntimeException {
        InvocationFailed(Throwable cause) {
            super(cause);
        }
    }
}
