package com.eaio.approval.application.rule;

import java.math.BigDecimal;
import java.util.Collection;
import java.util.LinkedHashMap;
import java.util.Map;
import java.util.Objects;
import java.util.Set;

import com.eaio.approval.api.ApprovalErrorCode;
import com.eaio.common.exception.BusinessException;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;

public final class ConditionEvaluator {

    private static final Logger log = LoggerFactory.getLogger(ConditionEvaluator.class);
    public static final Set<String> ALLOWED_FIELDS = Set.of("amount", "applicantLevel", "orgId");
    private static final Set<String> OPERATORS = Set.of(
            "EQ", "NE", "GT", "GE", "LT", "LE", "IN", "NOT_IN", "CONTAINS", "IS_NULL", "NOT_NULL", "BETWEEN");
    private static final Set<String> LEAF_KEYS = Set.of("field", "op", "value");
    private static final int MAX_DEPTH = 3;

    private ConditionEvaluator() {
    }

    public static void validate(Map<String, Object> condition) {
        if (condition == null || condition.isEmpty()) {
            return;
        }
        validateNode(condition, 1);
    }

    public static boolean evaluate(Map<String, Object> condition, Map<String, Object> variables) {
        if (condition == null || condition.isEmpty()) {
            return true;
        }
        return evaluateNode(condition, variables == null ? Map.of() : variables);
    }

    private static void validateNode(Map<String, Object> node, int depth) {
        if (depth > MAX_DEPTH) {
            throw invalid("条件嵌套过深");
        }
        if (node.containsKey("all") || node.containsKey("any")) {
            String key = node.containsKey("all") ? "all" : "any";
            if (node.size() != 1) {
                throw invalid("组合条件节点不能包含额外字段: " + key);
            }
            Object value = node.get(key);
            if (!(value instanceof Collection<?> children) || children.isEmpty()) {
                throw invalid("组合条件节点必须是非空数组: " + key);
            }
            for (Object child : children) {
                if (!(child instanceof Map<?, ?> map)) {
                    throw invalid("组合条件子节点必须是对象");
                }
                validateNode(stringMap(map), depth + 1);
            }
            return;
        }
        if (node.containsKey("not")) {
            if (node.size() != 1) {
                throw invalid("not 节点不能包含额外字段");
            }
            Object value = node.get("not");
            if (!(value instanceof Map<?, ?> map)) {
                throw invalid("not 节点必须是对象");
            }
            validateNode(stringMap(map), depth + 1);
            return;
        }
        for (String key : node.keySet()) {
            if (!LEAF_KEYS.contains(key)) {
                throw invalid("未知条件字段: " + key);
            }
        }
        Object field = node.get("field");
        if (!(field instanceof String fieldName) || !ALLOWED_FIELDS.contains(fieldName)) {
            throw invalid("条件字段不在白名单内: " + field);
        }
        Object op = node.get("op");
        if (!(op instanceof String operator) || !OPERATORS.contains(operator)) {
            throw invalid("不支持的条件运算符: " + op);
        }
        Object value = node.get("value");
        switch (operator) {
            case "IS_NULL", "NOT_NULL" -> {
                if (value != null) {
                    throw invalid("条件运算符不接受值: " + operator);
                }
            }
            case "IN", "NOT_IN" -> {
                if (!(value instanceof Collection<?> list) || list.isEmpty()
                        || list.stream().anyMatch(ConditionEvaluator::notScalar)) {
                    throw invalid("IN/NOT_IN 条件值必须是非空标量数组");
                }
            }
            case "BETWEEN" -> {
                if (!(value instanceof Collection<?> list) || list.size() != 2
                        || list.stream().anyMatch(ConditionEvaluator::notScalar)) {
                    throw invalid("BETWEEN 条件值必须是两个标量");
                }
            }
            default -> {
                if (value == null || notScalar(value)) {
                    throw invalid("条件值必须是标量: " + operator);
                }
            }
        }
    }

    private static boolean evaluateNode(Map<String, Object> node, Map<String, Object> vars) {
        if (node.containsKey("all")) {
            return children(node.get("all")).stream().allMatch(child -> evaluateNode(child, vars));
        }
        if (node.containsKey("any")) {
            return children(node.get("any")).stream().anyMatch(child -> evaluateNode(child, vars));
        }
        if (node.containsKey("not")) {
            return !evaluateNode(stringMap((Map<?, ?>) node.get("not")), vars);
        }
        String field = String.valueOf(node.get("field"));
        String operator = String.valueOf(node.get("op"));
        Object actual = vars.get(field);
        Object expected = node.get("value");
        return switch (operator) {
            case "IS_NULL" -> actual == null;
            case "NOT_NULL" -> actual != null;
            case "EQ" -> equal(actual, expected);
            case "NE" -> !equal(actual, expected);
            case "GT" -> greater(compare(actual, expected), 0);
            case "GE" -> greater(compare(actual, expected), -1);
            case "LT" -> less(compare(actual, expected), 0);
            case "LE" -> less(compare(actual, expected), 1);
            case "BETWEEN" -> {
                Object[] pair = ((Collection<?>) expected).toArray();
                Integer low = compare(actual, pair[0]);
                Integer high = compare(actual, pair[1]);
                yield low != null && high != null && low >= 0 && high <= 0;
            }
            case "IN" -> ((Collection<?>) expected).stream().anyMatch(item -> equal(actual, item));
            case "NOT_IN" -> ((Collection<?>) expected).stream().noneMatch(item -> equal(actual, item));
            case "CONTAINS" -> contains(actual, expected);
            default -> false;
        };
    }

    private static boolean equal(Object actual, Object expected) {
        if (actual == null || expected == null) {
            return false;
        }
        BigDecimal a = decimal(actual);
        BigDecimal b = decimal(expected);
        if (a != null && b != null) {
            return a.compareTo(b) == 0;
        }
        if (actual instanceof Number || expected instanceof Number) {
            log.warn("审批条件比较类型不匹配: operator=EQ actualType={} expectedType={}",
                    typeName(actual), typeName(expected));
            return false;
        }
        return Objects.equals(String.valueOf(actual), String.valueOf(expected));
    }

    private static Integer compare(Object actual, Object expected) {
        if (actual == null || expected == null) {
            log.warn("审批条件数值比较操作数为空: actualType={} expectedType={}",
                    typeName(actual), typeName(expected));
            return null;
        }
        BigDecimal a = decimal(actual);
        BigDecimal b = decimal(expected);
        if (a != null && b != null) {
            return a.compareTo(b);
        }
        if (actual instanceof Number || expected instanceof Number) {
            log.warn("审批条件数值比较类型不匹配: actualType={} expectedType={}",
                    typeName(actual), typeName(expected));
            return null;
        }
        return String.valueOf(actual).compareTo(String.valueOf(expected));
    }

    private static String typeName(Object value) {
        return value == null ? "null" : value.getClass().getSimpleName();
    }

    private static boolean greater(Integer comparison, int threshold) {
        return comparison != null && comparison > threshold;
    }

    private static boolean less(Integer comparison, int threshold) {
        return comparison != null && comparison < threshold;
    }

    private static boolean contains(Object actual, Object expected) {
        if (actual == null || expected == null) {
            return false;
        }
        if (actual instanceof Collection<?> collection) {
            return collection.stream().anyMatch(item -> equal(item, expected));
        }
        return String.valueOf(actual).contains(String.valueOf(expected));
    }

    private static boolean notScalar(Object value) {
        return value == null || value instanceof Map<?, ?> || value instanceof Collection<?>;
    }

    private static BigDecimal decimal(Object value) {
        if (value instanceof BigDecimal decimal) {
            return decimal;
        }
        if (value instanceof Number number) {
            try {
                return new BigDecimal(number.toString());
            } catch (NumberFormatException ex) {
                log.warn("审批条件数值无法解析: type={} value={}", number.getClass().getSimpleName(), number);
                return null;
            }
        }
        if (value instanceof String text) {
            try {
                return new BigDecimal(text.trim());
            } catch (NumberFormatException ex) {
                return null;
            }
        }
        return null;
    }

    private static Collection<Map<String, Object>> children(Object value) {
        if (!(value instanceof Collection<?> list)) {
            return java.util.List.of();
        }
        return list.stream().map(item -> stringMap((Map<?, ?>) item)).toList();
    }

    private static Map<String, Object> stringMap(Map<?, ?> map) {
        if (map == null) {
            throw invalid("条件节点必须是对象");
        }
        Map<String, Object> result = new LinkedHashMap<>();
        for (Map.Entry<?, ?> entry : map.entrySet()) {
            result.put(String.valueOf(entry.getKey()), entry.getValue());
        }
        return result;
    }

    private static BusinessException invalid(String message) {
        return new BusinessException(ApprovalErrorCode.APR_RULE_INVALID, message);
    }
}
