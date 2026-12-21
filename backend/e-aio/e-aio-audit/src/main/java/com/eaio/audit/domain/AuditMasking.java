package com.eaio.audit.domain;

import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Set;
import java.util.regex.Pattern;

public final class AuditMasking {
    private static final Set<String> SENSITIVE_KEYS = Set.of(
            "password", "passwd", "secret", "token", "authorization", "credential",
            "idcard", "idno", "bankcard", "cardno", "phone", "mobile", "email",
            "salary", "access_token", "refresh_token", "private_key");
    private static final Pattern IPV4 = Pattern.compile("^(\\d{1,3})\\.(\\d{1,3})\\.(\\d{1,3})\\.(\\d{1,3})$");
    private static final Set<String> PHONE_KEYS = Set.of("phone", "mobile");
    private static final Set<String> EMAIL_KEYS = Set.of("email");
    private static final Set<String> ID_KEYS = Set.of("idcard", "idno");
    private static final Set<String> CARD_KEYS = Set.of("bankcard", "cardno");

    private AuditMasking() {
    }

    public static Map<String, Object> maskSnapshot(Map<String, Object> snapshot, Set<String> sensitivePaths) {
        if (snapshot == null) {
            return null;
        }
        return maskMap(snapshot, "", sensitivePaths);
    }

    @SuppressWarnings("unchecked")
    private static Map<String, Object> maskMap(Map<?, ?> source, String prefix, Set<String> sensitivePaths) {
        Map<String, Object> result = new LinkedHashMap<>();
        for (Map.Entry<?, ?> entry : source.entrySet()) {
            String key = String.valueOf(entry.getKey());
            String path = prefix.isEmpty() ? key : prefix + "." + key;
            Object value = entry.getValue();
            if (isSensitive(key, path, sensitivePaths)) {
                result.put(key, maskValue(key, value));
            } else if (value instanceof Map<?, ?> map) {
                result.put(key, maskMap(map, path, sensitivePaths));
            } else if (value instanceof List<?> list) {
                result.put(key, maskList(list, path, sensitivePaths));
            } else {
                result.put(key, value);
            }
        }
        return result;
    }

    private static List<Object> maskList(List<?> source, String path, Set<String> sensitivePaths) {
        List<Object> result = new ArrayList<>();
        for (Object value : source) {
            if (value instanceof Map<?, ?> map) {
                result.add(maskMap(map, path, sensitivePaths));
            } else if (value instanceof List<?> list) {
                result.add(maskList(list, path, sensitivePaths));
            } else {
                result.add(value);
            }
        }
        return result;
    }

    private static boolean isSensitive(String key, String path, Set<String> sensitivePaths) {
        String lower = key.toLowerCase(Locale.ROOT);
        if (SENSITIVE_KEYS.contains(lower)) {
            return true;
        }
        if (sensitivePaths != null) {
            for (String sensitive : sensitivePaths) {
                if (path.equals(sensitive) || path.startsWith(sensitive + ".") || lower.matches(sensitive)) {
                    return true;
                }
            }
        }
        return false;
    }

    private static Object maskValue(String key, Object value) {
        if (value == null) {
            return null;
        }
        String text = String.valueOf(value);
        String lower = key.toLowerCase(Locale.ROOT);
        if (PHONE_KEYS.contains(lower)) {
            return text.length() >= 7 ? text.substring(0, 3) + "****" + text.substring(text.length() - 4) : "****";
        }
        if (EMAIL_KEYS.contains(lower)) {
            int at = text.indexOf('@');
            return at > 1 ? text.charAt(0) + "***" + text.substring(at) : "***";
        }
        if (ID_KEYS.contains(lower)) {
            return text.length() > 8 ? text.substring(0, 4) + "**********" + text.substring(text.length() - 4) : "****";
        }
        if (CARD_KEYS.contains(lower)) {
            return text.length() > 8 ? text.substring(0, 4) + "********" + text.substring(text.length() - 4) : "****";
        }
        return "******";
    }

    public static String maskIp(String ip, String policy) {
        if (ip == null || "none".equalsIgnoreCase(policy)) {
            return ip;
        }
        if ("full".equalsIgnoreCase(policy)) {
            return "***.***.***.***";
        }
        var matcher = IPV4.matcher(ip);
        if (matcher.matches()) {
            return matcher.group(1) + "." + matcher.group(2) + ".*.*";
        }
        if (ip.contains(":")) {
            String[] groups = ip.split(":");
            return groups.length > 4 ? String.join(":", java.util.Arrays.copyOf(groups, 4)) + ":*:*:*:*" : "*:*:*:*:*:*:*:*";
        }
        return "***.***.***.***";
    }

    public static String truncate(String value, int max) {
        if (value == null || value.length() <= max) {
            return value;
        }
        return value.substring(0, max);
    }

    public static <T> Map<String, Object> truncateSnapshot(Map<String, Object> snapshot, int maxBytes) {
        if (snapshot == null) {
            return null;
        }
        String json = com.eaio.common.json.JsonUtils.toJson(snapshot);
        if (json.getBytes(java.nio.charset.StandardCharsets.UTF_8).length <= maxBytes) {
            return snapshot;
        }
        Map<String, Object> truncated = new LinkedHashMap<>();
        truncated.put("_truncated", true);
        truncated.put("_originalBytes", json.getBytes(java.nio.charset.StandardCharsets.UTF_8).length);
        return truncated;
    }
}
