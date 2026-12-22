package com.eaio.workflow.application.definition;

import java.math.BigDecimal;
import java.util.List;
import java.util.Map;
import java.util.Set;

import com.eaio.common.exception.BusinessException;
import com.eaio.common.exception.JsonException;
import com.eaio.common.json.JsonUtils;
import com.eaio.workflow.api.WorkflowErrorCode;

public final class ConditionEvaluator {

    private static final Set<String> OPS = Set.of(
            "EQ", "NE", "GT", "GE", "LT", "LE", "IN", "NOT_IN", "CONTAINS", "IS_NULL", "NOT_NULL", "BETWEEN");
    private static final int MAX_DEPTH = 3;

    private ConditionEvaluator() {
    }

    public static boolean evaluate(String conditionJson, Map<String, Object> variables) {
        if (conditionJson == null || conditionJson.isBlank()) {
            throw conditionError("条件不能为空");
        }
        Map<String, Object> node;
        try {
            node = JsonUtils.toMap(conditionJson);
        } catch (JsonException e) {
            throw conditionError("条件不是合法 JSON 对象");
        }
        if (node == null) {
            throw conditionError("条件必须是 JSON 对象");
        }
        Map<String, Object> safeVariables = variables == null ? Map.of() : variables;
        return evaluateNode(node, safeVariables, 1);
    }

    private static boolean evaluateNode(Map<String, Object> node, Map<String, Object> variables, int level) {
        int groupCount = (node.containsKey("all") ? 1 : 0) + (node.containsKey("any") ? 1 : 0)
                + (node.containsKey("not") ? 1 : 0);
        if (groupCount > 0) {
            if (groupCount > 1) {
                throw conditionError("条件不能同时包含 all、any、not");
            }
            if (level > MAX_DEPTH) {
                throw conditionError("条件嵌套深度超过 3 层");
            }
            if (node.containsKey("all")) {
                return evaluateGroup(node.get("all"), variables, level, true);
            }
            if (node.containsKey("any")) {
                return evaluateGroup(node.get("any"), variables, level, false);
            }
            Object sub = node.get("not");
            if (!(sub instanceof Map<?, ?> subMap)) {
                throw conditionError("not 条件必须是对象");
            }
            return !evaluateNode(stringKeyMap(subMap), variables, level + 1);
        }
        return evaluateLeaf(node, variables);
    }

    private static boolean evaluateGroup(Object raw, Map<String, Object> variables, int level, boolean all) {
        if (!(raw instanceof List<?> items) || items.isEmpty()) {
            throw conditionError(all ? "all 条件组必须是非空数组" : "any 条件组必须是非空数组");
        }
        for (Object item : items) {
            if (!(item instanceof Map<?, ?> itemMap)) {
                throw conditionError("条件组元素必须是对象");
            }
            boolean value = evaluateNode(stringKeyMap(itemMap), variables, level + 1);
            if (all && !value) {
                return false;
            }
            if (!all && value) {
                return true;
            }
        }
        return all;
    }

    private static boolean evaluateLeaf(Map<String, Object> node, Map<String, Object> variables) {
        Object fieldRaw = node.get("field");
        if (!(fieldRaw instanceof String field) || field.isBlank()) {
            throw conditionError("条件缺少 field");
        }
        Object opRaw = node.get("op");
        if (!(opRaw instanceof String op) || !OPS.contains(op)) {
            throw conditionError("条件运算符非法: " + opRaw);
        }
        if ("IS_NULL".equals(op)) {
            return isNullValue(variables.get(field));
        }
        if ("NOT_NULL".equals(op)) {
            return !isNullValue(variables.get(field));
        }
        if (!variables.containsKey(field)) {
            throw new BusinessException(WorkflowErrorCode.WF_VARIABLE_INVALID, "条件变量缺失: " + field);
        }
        Object actual = variables.get(field);
        if (actual == null) {
            return false;
        }
        if ("BETWEEN".equals(op)) {
            Object min;
            Object max;
            if (node.containsKey("min") || node.containsKey("max")) {
                if (!node.containsKey("min") || !node.containsKey("max")) {
                    throw conditionError("BETWEEN 必须同时提供 min 与 max");
                }
                min = node.get("min");
                max = node.get("max");
            } else {
                Object value = node.get("value");
                if (!(value instanceof List<?> range) || range.size() != 2) {
                    throw conditionError("BETWEEN 的 value 必须是两个元素的数组");
                }
                min = range.get(0);
                max = range.get(1);
            }
            return compare(actual, min) >= 0 && compare(actual, max) <= 0;
        }
        if ("IN".equals(op) || "NOT_IN".equals(op)) {
            Object value = node.get("value");
            if (!(value instanceof List<?> values) || values.isEmpty()) {
                throw conditionError(op + " 的 value 必须是非空数组");
            }
            boolean contained = false;
            for (Object item : values) {
                if (valueEquals(actual, item)) {
                    contained = true;
                    break;
                }
            }
            return "IN".equals(op) == contained;
        }
        if ("CONTAINS".equals(op)) {
            Object value = node.get("value");
            if (actual instanceof String text) {
                return value instanceof String part && text.contains(part);
            }
            if (actual instanceof List<?> list) {
                for (Object item : list) {
                    if (valueEquals(item, value)) {
                        return true;
                    }
                }
            }
            return false;
        }
        if (!node.containsKey("value")) {
            throw conditionError("条件缺少 value: " + field);
        }
        Object expected = node.get("value");
        return switch (op) {
            case "EQ" -> valueEquals(actual, expected);
            case "NE" -> !valueEquals(actual, expected);
            case "GT" -> compare(actual, expected) > 0;
            case "GE" -> compare(actual, expected) >= 0;
            case "LT" -> compare(actual, expected) < 0;
            case "LE" -> compare(actual, expected) <= 0;
            default -> throw conditionError("条件运算符非法: " + op);
        };
    }

    private static boolean isNullValue(Object value) {
        return value == null;
    }

    private static boolean valueEquals(Object left, Object right) {
        if (left == null || right == null) {
            return left == null && right == null;
        }
        BigDecimal leftNumber = asNumber(left);
        BigDecimal rightNumber = asNumber(right);
        if (leftNumber != null && rightNumber != null) {
            return leftNumber.compareTo(rightNumber) == 0;
        }
        if (left instanceof String && right instanceof String) {
            return left.equals(right);
        }
        if (left instanceof Boolean && right instanceof Boolean) {
            return left.equals(right);
        }
        return false;
    }

    private static int compare(Object left, Object right) {
        BigDecimal leftNumber = asNumber(left);
        BigDecimal rightNumber = asNumber(right);
        if (leftNumber != null && rightNumber != null) {
            return leftNumber.compareTo(rightNumber);
        }
        if (left instanceof String leftText && right instanceof String rightText) {
            return leftText.compareTo(rightText);
        }
        return Integer.MIN_VALUE;
    }

    private static BigDecimal asNumber(Object value) {
        if (value instanceof Number number) {
            try {
                return new BigDecimal(number.toString());
            } catch (NumberFormatException ignored) {
                return null;
            }
        }
        return null;
    }

    private static Map<String, Object> stringKeyMap(Map<?, ?> raw) {
        Map<String, Object> result = new java.util.LinkedHashMap<>();
        for (Map.Entry<?, ?> entry : raw.entrySet()) {
            result.put(String.valueOf(entry.getKey()), entry.getValue());
        }
        return result;
    }

    private static BusinessException conditionError(String message) {
        return new BusinessException(WorkflowErrorCode.WF_CONDITION_INVALID, message);
    }
}
