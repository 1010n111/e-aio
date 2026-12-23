package com.eaio.audit.domain;

import com.eaio.common.json.JsonUtils;
import java.math.BigDecimal;
import java.time.Instant;
import java.util.AbstractMap.SimpleImmutableEntry;
import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.UUID;

public final class AuditHashFields {
    private AuditHashFields() {
    }

    private static Map.Entry<String, Object> e(String key, Object value) {
        return new SimpleImmutableEntry<>(key, value);
    }

    public static List<Map.Entry<String, Object>> event(
            UUID eventUid, String chainKey, long chainSeq, Instant occurredAt, long operatorId,
            String operatorName, long orgId, String module, String action, String objectType,
            String objectId, String summary, Map<String, Object> before, Map<String, Object> after,
            String result, Integer errorCode, String ip, String userAgent, String traceId,
            String requestPath, Integer durationMs, String idempotencyKey, String source) {
        List<Map.Entry<String, Object>> fields = new ArrayList<>();
        fields.add(e("event_uid", eventUid));
        fields.add(e("chain_key", chainKey));
        fields.add(e("chain_seq", chainSeq));
        fields.add(e("occurred_at", occurredAt));
        fields.add(e("operator_id", operatorId));
        fields.add(e("operator_name", operatorName));
        fields.add(e("org_id", orgId));
        fields.add(e("module", module));
        fields.add(e("action", action));
        fields.add(e("object_type", objectType));
        fields.add(e("object_id", objectId));
        fields.add(e("summary", summary));
        fields.add(e("before_value", normalize(before)));
        fields.add(e("after_value", normalize(after)));
        fields.add(e("result", result));
        fields.add(e("error_code", errorCode));
        fields.add(e("ip", ip));
        fields.add(e("user_agent", userAgent));
        fields.add(e("trace_id", traceId));
        fields.add(e("request_path", requestPath));
        fields.add(e("duration_ms", durationMs));
        fields.add(e("idempotency_key", idempotencyKey));
        fields.add(e("source", source));
        return fields;
    }

    public static List<Map.Entry<String, Object>> login(
            UUID eventUid, String chainKey, long chainSeq, Instant occurredAt, String username,
            Long userId, String loginType, String result, String failReason, String ip,
            String device, String sessionId, String traceId, String userAgent) {
        List<Map.Entry<String, Object>> fields = new ArrayList<>();
        fields.add(e("event_uid", eventUid));
        fields.add(e("chain_key", chainKey));
        fields.add(e("chain_seq", chainSeq));
        fields.add(e("occurred_at", occurredAt));
        fields.add(e("username", username));
        fields.add(e("user_id", userId));
        fields.add(e("login_type", loginType));
        fields.add(e("result", result));
        fields.add(e("fail_reason", failReason));
        fields.add(e("ip", ip));
        fields.add(e("device", device));
        fields.add(e("session_id", sessionId));
        fields.add(e("trace_id", traceId));
        fields.add(e("user_agent", userAgent));
        return fields;
    }

    public static List<Map.Entry<String, Object>> permission(
            UUID eventUid, String chainKey, long chainSeq, Instant occurredAt, long operatorId,
            String operatorName, long orgId, Long targetUserId, Long targetRoleId, Long targetOrgId,
            String changeType, String objectType, String objectId, Map<String, Object> before,
            Map<String, Object> after, String result, Integer errorCode, String summary,
            String traceId, String idempotencyKey, String source) {
        List<Map.Entry<String, Object>> fields = new ArrayList<>();
        fields.add(e("event_uid", eventUid));
        fields.add(e("chain_key", chainKey));
        fields.add(e("chain_seq", chainSeq));
        fields.add(e("occurred_at", occurredAt));
        fields.add(e("operator_id", operatorId));
        fields.add(e("operator_name", operatorName));
        fields.add(e("org_id", orgId));
        fields.add(e("target_user_id", targetUserId));
        fields.add(e("target_role_id", targetRoleId));
        fields.add(e("target_org_id", targetOrgId));
        fields.add(e("change_type", changeType));
        fields.add(e("object_type", objectType));
        fields.add(e("object_id", objectId));
        fields.add(e("before_snapshot", normalize(before)));
        fields.add(e("after_snapshot", normalize(after)));
        fields.add(e("result", result));
        fields.add(e("error_code", errorCode));
        fields.add(e("summary", summary));
        fields.add(e("trace_id", traceId));
        fields.add(e("idempotency_key", idempotencyKey));
        fields.add(e("source", source));
        return fields;
    }

    public static List<Map.Entry<String, Object>> fin(
            UUID eventUid, String chainKey, long chainSeq, Instant occurredAt, String bizType,
            String bizId, String period, String action, BigDecimal amount, String currency,
            long orgId, long operatorId, String operatorName, String summary, Map<String, Object> detail,
            String result, Integer errorCode, String traceId, String source) {
        List<Map.Entry<String, Object>> fields = new ArrayList<>();
        fields.add(e("event_uid", eventUid));
        fields.add(e("chain_key", chainKey));
        fields.add(e("chain_seq", chainSeq));
        fields.add(e("occurred_at", occurredAt));
        fields.add(e("biz_type", bizType));
        fields.add(e("biz_id", bizId));
        fields.add(e("period", period));
        fields.add(e("action", action));
        fields.add(e("amount", amount));
        fields.add(e("currency", currency));
        fields.add(e("org_id", orgId));
        fields.add(e("operator_id", operatorId));
        fields.add(e("operator_name", operatorName));
        fields.add(e("summary", summary));
        fields.add(e("detail", normalize(detail)));
        fields.add(e("result", result));
        fields.add(e("error_code", errorCode));
        fields.add(e("trace_id", traceId));
        fields.add(e("source", source));
        return fields;
    }

    public static Map<String, Object> parseJson(String json) {
        if (json == null || json.isBlank()) {
            return null;
        }
        return normalizeMap(JsonUtils.toMap(json));
    }

    public static Object normalize(Object value) {
        if (value instanceof Map<?, ?> map) {
            return normalizeMap(map);
        }
        if (value instanceof List<?> list) {
            List<Object> result = new ArrayList<>();
            for (Object item : list) {
                result.add(normalize(item));
            }
            return result;
        }
        if (value instanceof Double d) {
            return BigDecimal.valueOf(d);
        }
        if (value instanceof Float f) {
            return new BigDecimal(f.toString());
        }
        return value;
    }

    public static Map<String, Object> normalizeMap(Map<?, ?> source) {
        if (source == null) {
            return new LinkedHashMap<>();
        }
        Map<String, Object> result = new LinkedHashMap<>();
        for (Map.Entry<?, ?> entry : source.entrySet()) {
            result.put(String.valueOf(entry.getKey()), normalize(entry.getValue()));
        }
        return result;
    }
}
