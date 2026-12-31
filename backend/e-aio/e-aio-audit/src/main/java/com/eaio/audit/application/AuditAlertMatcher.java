package com.eaio.audit.application;

import com.eaio.audit.api.dto.AuditEventCmd;
import com.eaio.audit.config.AuditProperties;
import com.eaio.audit.infrastructure.persistence.entity.AlertEntity;
import com.eaio.audit.infrastructure.persistence.entity.AlertRuleEntity;
import com.eaio.audit.infrastructure.persistence.mapper.AuditAlertMapper;
import com.eaio.audit.infrastructure.persistence.mapper.AuditAlertRuleMapper;
import com.eaio.common.id.IdGenerator;
import java.math.BigDecimal;
import java.nio.charset.StandardCharsets;
import java.security.MessageDigest;
import java.time.Instant;
import java.time.temporal.ChronoUnit;
import java.util.ArrayDeque;
import java.util.Deque;
import java.util.HexFormat;
import java.util.List;
import java.util.Map;
import java.util.concurrent.ConcurrentHashMap;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.boot.autoconfigure.condition.ConditionalOnProperty;
import org.springframework.stereotype.Service;

@Service
@ConditionalOnProperty(name = "spring.datasource.url")
public class AuditAlertMatcher {
    private static final Logger log = LoggerFactory.getLogger(AuditAlertMatcher.class);

    private final AuditAlertRuleMapper ruleMapper;
    private final AuditAlertMapper alertMapper;
    private final IdGenerator idGenerator;
    private final AuditAlertNotificationService notificationService;
    private final AuditProperties props;
    private final ConcurrentHashMap<String, Deque<WindowSample>> windows = new ConcurrentHashMap<>();
    private volatile List<AlertRuleEntity> ruleCache;
    private volatile Instant ruleCacheAt = Instant.EPOCH;

    public AuditAlertMatcher(AuditAlertRuleMapper ruleMapper, AuditAlertMapper alertMapper, IdGenerator idGenerator,
            AuditProperties props, AuditAlertNotificationService notificationService) {
        this.ruleMapper = ruleMapper;
        this.alertMapper = alertMapper;
        this.idGenerator = idGenerator;
        this.props = props;
        this.notificationService = notificationService;
    }

    public void match(AuditEventCmd event) {
        if (event == null || !props.getAlert().isEnabled()) {
            return;
        }
        try {
            List<AlertRuleEntity> rules = cachedRules();
            if (rules == null) {
                return;
            }
            for (AlertRuleEntity rule : rules) {
                if (!Boolean.TRUE.equals(rule.getEnabled()) || rule.getMatchExpr() == null
                        || !scopeMatches(rule.getScope(), event)) {
                    continue;
                }
                try {
                    evaluate(rule, event);
                } catch (RuntimeException ex) {
                    log.warn("审计告警规则求值失败，已跳过 ruleCode={}: {}", rule.getRuleCode(), ex.getMessage());
                }
            }
        } catch (RuntimeException ex) {
            log.warn("审计告警规则加载失败: {}", ex.getMessage());
        }
    }

    private List<AlertRuleEntity> cachedRules() {
        Instant now = Instant.now();
        List<AlertRuleEntity> cached = ruleCache;
        if (cached != null && ruleCacheAt.plusSeconds(60).isAfter(now)) {
            return cached;
        }
        synchronized (this) {
            if (ruleCache == null || !ruleCacheAt.plusSeconds(60).isAfter(now)) {
                List<AlertRuleEntity> loaded = ruleMapper.selectList(null);
                ruleCache = loaded == null ? List.of() : loaded;
                ruleCacheAt = now;
            }
            return ruleCache;
        }
    }

    private void evaluate(AlertRuleEntity rule, AuditEventCmd event) {
        AlertExprParser.Expr expr = AlertExprParser.parse(rule.getMatchExpr());
        WindowEvalContext ctx = new WindowEvalContext(rule, event);
        if (!expr.test(ctx)) {
            return;
        }
        Instant occurred = event.occurredAt() == null ? Instant.now() : event.occurredAt();
        int window = rule.getWindowSeconds() != null && rule.getWindowSeconds() > 0
                ? rule.getWindowSeconds() : (ctx.lastWindow > 0 ? ctx.lastWindow : 60);
        Instant windowStart = occurred.truncatedTo(ChronoUnit.SECONDS);
        long epoch = windowStart.getEpochSecond();
        windowStart = Instant.ofEpochSecond(epoch - Math.floorMod(epoch, window));
        String subject = subjectKey(rule, event);
        String fingerprint = sha256(rule.getRuleCode() + "|" + subject + "|" + windowStart);
        BigDecimal hitValue = ctx.lastAggregate == null ? BigDecimal.ONE
                : BigDecimal.valueOf(ctx.lastAggregate);
        AlertEntity alert = new AlertEntity();
        alert.setId(idGenerator.nextId());
        alert.setRuleCode(rule.getRuleCode());
        alert.setLevel(rule.getLevel() == null ? 1 : rule.getLevel());
        alert.setFingerprint(fingerprint);
        alert.setSubjectKey(subject);
        alert.setChainKey(event.chainKey());
        boolean windowed = hasWindowFunction(rule);
        alert.setEventUid(windowed && rule.getWindowSeconds() != null
                && window == rule.getWindowSeconds() ? null : event.eventUid());
        alert.setWindowStart(windowStart);
        alert.setHitValue(hitValue);
        alert.setDetail(("rule=" + rule.getRuleCode() + ", value=" + hitValue + ", eventUid="
                + event.eventUid()).substring(0, Math.min(2048,
                        ("rule=" + rule.getRuleCode() + ", value=" + hitValue + ", eventUid="
                                + event.eventUid()).length())));
        alert.setNotifyChannel(rule.getNotifyChannel() == null ? "SITE" : rule.getNotifyChannel());
        notificationService.prepare(alert);
        alert.setAckStatus("OPEN");
        alert.setCreatedAt(Instant.now());
        alert.setCreatedBy(0L);
        int inserted = alertMapper.insertIfAbsent(alert);
        if (inserted > 0) {
            if ("SITE".equals(alert.getNotifyChannel())) {
                log.warn("审计告警触发（SITE 通知渠道尚未接入 portal，仅落库） ruleCode={} value={}",
                        rule.getRuleCode(), hitValue);
            } else {
                log.error("审计告警触发 ruleCode={} value={}", rule.getRuleCode(), hitValue);
            }
        }
    }

    private boolean hasWindowFunction(AlertRuleEntity rule) {
        String expr = rule.getMatchExpr();
        return expr.contains("count(") || expr.contains("distinctCount(") || expr.contains("sum(")
                || expr.contains("metric(");
    }

    private static boolean scopeMatches(String scope, AuditEventCmd event) {
        if (scope == null || scope.isBlank() || "ALL".equalsIgnoreCase(scope)) {
            return true;
        }
        if (scope.startsWith("ORG:")) {
            return String.valueOf(event.orgId()).equals(scope.substring(4));
        }
        if (scope.startsWith("PERM:")) {
            return event.chainKey() != null && event.chainKey().startsWith("PERM:");
        }
        if (scope.startsWith("LOGIN:")) {
            return event.chainKey() != null && event.chainKey().startsWith("LOGIN:");
        }
        if (scope.startsWith("FIN:")) {
            return event.chainKey() != null && event.chainKey().startsWith("FIN:");
        }
        if ("GLOBAL".equals(scope)) {
            return event.chainKey() == null || event.chainKey().equals("GLOBAL");
        }
        return true;
    }

    private static String subjectKey(AlertRuleEntity rule, AuditEventCmd event) {
        if (event.operatorId() != null) {
            return "operator:" + event.operatorId();
        }
        if (event.orgId() != null) {
            return "org:" + event.orgId();
        }
        return "chain:" + (event.chainKey() == null ? "GLOBAL" : event.chainKey());
    }

    private static String sha256(String text) {
        try {
            byte[] digest = MessageDigest.getInstance("SHA-256")
                    .digest(text.getBytes(StandardCharsets.UTF_8));
            return HexFormat.of().formatHex(digest);
        } catch (Exception ex) {
            throw new IllegalStateException(ex);
        }
    }

    private final class WindowEvalContext implements AlertExprParser.EvalContext {
        private final AlertRuleEntity rule;
        private final AuditEventCmd event;
        private final Instant now;
        private Float lastAggregate;
        private int lastWindow;

        WindowEvalContext(AlertRuleEntity rule, AuditEventCmd event) {
            this.rule = rule;
            this.event = event;
            this.now = event.occurredAt() == null ? Instant.now() : event.occurredAt();
        }

        @Override
        public Object eventField(String field) {
            return switch (field) {
                case "action" -> event.action() == null ? null : event.action().name();
                case "module" -> event.module();
                case "result" -> event.result() == null ? null : event.result().name();
                case "orgId" -> event.orgId();
                case "operatorId" -> event.operatorId();
                case "objectType" -> event.objectType();
                case "bizType" -> mapValue("bizType");
                case "amount" -> mapValue("amount");
                case "source" -> event.source() == null ? null : event.source().name();
                default -> null;
            };
        }

        private Object mapValue(String key) {
            Map<String, Object> after = event.afterValue();
            if (after != null && after.containsKey(key)) {
                return after.get(key);
            }
            Map<String, Object> before = event.beforeValue();
            return before == null ? null : before.get(key);
        }

        @Override
        public Instant occurredAt() {
            return now;
        }

        @Override
        public Long count(int windowSeconds) {
            lastWindow = windowSeconds;
            Deque<WindowSample> samples = window("count", null, windowSeconds);
            synchronized (samples) {
                samples.addLast(new WindowSample(now, 1.0, null));
                prune(samples, windowSeconds);
                lastAggregate = (float) samples.size();
                return (long) samples.size();
            }
        }

        @Override
        public Long distinctCount(String field, int windowSeconds) {
            lastWindow = windowSeconds;
            Deque<WindowSample> samples = window("distinctCount:" + field, field, windowSeconds);
            synchronized (samples) {
                samples.addLast(new WindowSample(now, 1.0, String.valueOf(eventField(field))));
                prune(samples, windowSeconds);
                long distinct = samples.stream().map(WindowSample::distinct).distinct().count();
                lastAggregate = (float) distinct;
                return distinct;
            }
        }

        @Override
        public Double sum(String field, int windowSeconds) {
            lastWindow = windowSeconds;
            Object value = eventField(field);
            if (!(value instanceof Number number)) {
                return null;
            }
            Deque<WindowSample> samples = window("sum:" + field, field, windowSeconds);
            synchronized (samples) {
                samples.addLast(new WindowSample(now, number.doubleValue(), null));
                prune(samples, windowSeconds);
                double sum = samples.stream().mapToDouble(WindowSample::value).sum();
                lastAggregate = (float) sum;
                return sum;
            }
        }

        @Override
        public Double metric(String name, int windowSeconds) {
            lastWindow = windowSeconds;
            Double value = switch (name) {
                case "writeFailureRate" -> AlertMetrics.writeFailureRate(windowSeconds);
                default -> AlertMetrics.metric(name);
            };
            if (value != null) {
                lastAggregate = value.floatValue();
            }
            return value;
        }

        private Deque<WindowSample> window(String function, String field, int windowSeconds) {
            String key = rule.getRuleCode() + "|" + subjectKey(rule, event) + "|" + function + "|"
                    + (field == null ? "" : field) + "|" + windowSeconds;
            return windows.computeIfAbsent(key, k -> new ArrayDeque<>());
        }

        private void prune(Deque<WindowSample> samples, int windowSeconds) {
            Instant cutoff = now.minusSeconds(windowSeconds);
            while (!samples.isEmpty() && samples.peekFirst().at().isBefore(cutoff)) {
                samples.removeFirst();
            }
        }
    }

    private record WindowSample(Instant at, double value, String distinct) {
    }
}
