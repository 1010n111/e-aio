package com.eaio.mdm.application.config;

import java.math.BigDecimal;
import java.time.LocalDate;
import java.time.OffsetDateTime;
import java.util.HashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.regex.Pattern;
import java.util.regex.PatternSyntaxException;

import com.eaio.common.api.ErrorCode;
import com.eaio.common.exception.BusinessException;
import com.eaio.mdm.api.MdAttrDataType;
import com.eaio.mdm.api.MdmErrorCode;
import tools.jackson.databind.JsonNode;
import tools.jackson.databind.json.JsonMapper;

public final class MdmAttributeValidator {

    private static final int DEFAULT_STRING_MAX = 500;
    private static final int DEFAULT_TEXT_MAX = 10000;
    private static final int MAX_ENUM_VALUES = 50;
    private static final int MAX_JSON_BYTES = 16 * 1024;
    private static final JsonMapper JSON_MAPPER = JsonMapper.builder().build();

    private MdmAttributeValidator() {
    }

    public static void validateDefinition(MdAttrDataType dataType, Map<String, Object> validation) {
        Map<String, Object> config = validation == null ? Map.of() : validation;
        Set<String> allowed = allowedKeys(dataType);
        for (String key : config.keySet()) {
            if (!allowed.contains(key)) {
                throw invalid("validation 不支持键: " + key);
            }
        }
        switch (dataType) {
            case STRING -> validateLength(config, DEFAULT_STRING_MAX);
            case TEXT -> {
                int maxLength = intValue(config, "maxLength", DEFAULT_TEXT_MAX);
                if (maxLength > DEFAULT_TEXT_MAX) {
                    throw invalid("maxLength 超出上限");
                }
            }
            case NUMBER, DECIMAL -> validateRange(config, dataType == MdAttrDataType.DECIMAL);
            case ENUM -> validateEnumValues(config);
            case REF -> {
                Object refTypeCode = config.get("refTypeCode");
                if (config.containsKey("refTypeCode")
                        && (refTypeCode == null || refTypeCode.toString().isBlank())) {
                    throw invalid("refTypeCode 不能为空");
                }
            }
            default -> {
            }
        }
        if (dataType == MdAttrDataType.STRING && config.containsKey("regex")) {
            Object regex = config.get("regex");
            if (!(regex instanceof String value) || value.isEmpty()) {
                throw invalid("regex 必须为非空字符串");
            }
            try {
                Pattern.compile(value);
            } catch (PatternSyntaxException e) {
                throw invalid("regex 非法");
            }
        }
        if (dataType == MdAttrDataType.REF && !config.containsKey("refTypeCode")) {
            throw invalid("REF 必须配置 refTypeCode");
        }
    }

    public static void validateDefaultValue(MdAttrDataType dataType, Map<String, Object> validation,
            String defaultValue) {
        if (defaultValue == null) {
            return;
        }
        Map<String, Object> config = validation == null ? Map.of() : validation;
        try {
            switch (dataType) {
                case STRING -> validateStringValue(defaultValue, config);
                case TEXT -> validateTextValue(defaultValue, config);
                case NUMBER -> validateNumberValue(defaultValue, config);
                case DECIMAL -> validateDecimalValue(defaultValue, config);
                case DATE -> LocalDate.parse(defaultValue);
                case DATETIME -> OffsetDateTime.parse(defaultValue);
                case BOOL -> {
                    if (!"true".equalsIgnoreCase(defaultValue) && !"false".equalsIgnoreCase(defaultValue)) {
                        throw valueInvalid();
                    }
                }
                case ENUM -> {
                    Object values = config.get("enumValues");
                    if (!(values instanceof List<?> list) || list.stream().noneMatch(defaultValue::equals)) {
                        throw valueInvalid();
                    }
                }
                case REF -> {
                    if (!defaultValue.matches("^\\d+$")) {
                        throw valueInvalid();
                    }
                }
                case JSON -> {
                    if (defaultValue.getBytes(java.nio.charset.StandardCharsets.UTF_8).length > MAX_JSON_BYTES) {
                        throw valueInvalid();
                    }
                    JsonNode node = JSON_MAPPER.readTree(defaultValue);
                    if (node == null || !(node.isObject() || node.isArray())) {
                        throw valueInvalid();
                    }
                }
                default -> throw valueInvalid();
            }
        } catch (BusinessException e) {
            throw e;
        } catch (RuntimeException e) {
            throw valueInvalid();
        }
    }

    private static void validateStringValue(String value, Map<String, Object> config) {
        int length = value.length();
        int minLength = intValue(config, "minLength", 0);
        int maxLength = intValue(config, "maxLength", DEFAULT_STRING_MAX);
        if (length < minLength || length > maxLength) {
            throw valueInvalid();
        }
        if (config.get("regex") instanceof String regex && !Pattern.compile(regex).matcher(value).matches()) {
            throw valueInvalid();
        }
    }

    private static void validateTextValue(String value, Map<String, Object> config) {
        int length = value.length();
        int maxLength = intValue(config, "maxLength", DEFAULT_TEXT_MAX);
        if (length > maxLength) {
            throw valueInvalid();
        }
    }

    private static void validateNumberValue(String value, Map<String, Object> config) {
        long number;
        try {
            number = Long.parseLong(value);
        } catch (NumberFormatException e) {
            throw valueInvalid();
        }
        BigDecimal decimal = BigDecimal.valueOf(number);
        checkRange(decimal, config);
    }

    private static void validateDecimalValue(String value, Map<String, Object> config) {
        BigDecimal decimal;
        try {
            decimal = new BigDecimal(value);
        } catch (NumberFormatException e) {
            throw valueInvalid();
        }
        int scale = intValue(config, "scale", 2);
        if (decimal.scale() > scale) {
            throw valueInvalid();
        }
        checkRange(decimal, config);
    }

    private static void checkRange(BigDecimal value, Map<String, Object> config) {
        if (config.containsKey("min")) {
            if (!(config.get("min") instanceof Number min) || value.compareTo(new BigDecimal(min.toString())) < 0) {
                throw valueInvalid();
            }
        }
        if (config.containsKey("max")) {
            if (!(config.get("max") instanceof Number max) || value.compareTo(new BigDecimal(max.toString())) > 0) {
                throw valueInvalid();
            }
        }
    }

    private static void validateLength(Map<String, Object> config, int maxAllowed) {
        int maxLength = intValue(config, "maxLength", maxAllowed);
        int minLength = intValue(config, "minLength", 0);
        if (maxLength > maxAllowed || minLength < 0 || minLength > maxLength) {
            throw invalid("长度约束非法");
        }
    }

    private static void validateRange(Map<String, Object> config, boolean decimal) {
        BigDecimal min = numberValue(config, "min");
        BigDecimal max = numberValue(config, "max");
        if (!decimal) {
            if ((config.containsKey("min") && !isIntegral(config.get("min")))
                    || (config.containsKey("max") && !isIntegral(config.get("max")))) {
                throw invalid("NUMBER 范围必须为整数");
            }
        }
        if (min != null && max != null && min.compareTo(max) > 0) {
            throw invalid("min 大于 max");
        }
        if (decimal) {
            int scale = intValue(config, "scale", 2);
            if (scale < 0 || scale > 6) {
                throw invalid("scale 超出 0..6");
            }
        }
    }

    private static void validateEnumValues(Map<String, Object> config) {
        Object raw = config.get("enumValues");
        if (!(raw instanceof List<?> values) || values.isEmpty() || values.size() > MAX_ENUM_VALUES) {
            throw invalid("enumValues 必须为 1..50 项列表");
        }
        Set<String> seen = new HashSet<>();
        for (Object item : values) {
            if (!(item instanceof String value) || value.isBlank() || !seen.add(value)) {
                throw invalid("enumValues 项非法或重复");
            }
        }
    }

    private static Set<String> allowedKeys(MdAttrDataType dataType) {
        return switch (dataType) {
            case STRING -> Set.of("regex", "minLength", "maxLength");
            case TEXT -> Set.of("maxLength");
            case NUMBER -> Set.of("min", "max");
            case DECIMAL -> Set.of("min", "max", "scale");
            case ENUM -> Set.of("enumValues");
            case REF -> Set.of("refTypeCode");
            default -> Set.of();
        };
    }

    private static int intValue(Map<String, Object> config, String key, int defaultValue) {
        if (!config.containsKey(key)) {
            return defaultValue;
        }
        Object raw = config.get(key);
        if (!(raw instanceof Integer || raw instanceof Long) || raw instanceof Boolean) {
            throw invalid(key + " 必须为整数");
        }
        long value = ((Number) raw).longValue();
        if (value < Integer.MIN_VALUE || value > Integer.MAX_VALUE) {
            throw invalid(key + " 超出范围");
        }
        return (int) value;
    }

    private static BigDecimal numberValue(Map<String, Object> config, String key) {
        if (!config.containsKey(key)) {
            return null;
        }
        Object raw = config.get(key);
        if (!(raw instanceof Number number) || raw instanceof Boolean) {
            throw invalid(key + " 必须为数字");
        }
        return new BigDecimal(number.toString());
    }

    private static boolean isIntegral(Object raw) {
        return raw instanceof Integer || raw instanceof Long || raw instanceof Short || raw instanceof Byte;
    }

    private static BusinessException invalid(String message) {
        return new BusinessException(ErrorCode.PARAM_INVALID, message);
    }

    private static BusinessException valueInvalid() {
        return new BusinessException(MdmErrorCode.MDM_ATTRIBUTE_VALUE_INVALID, "默认值不满足属性规则");
    }
}
