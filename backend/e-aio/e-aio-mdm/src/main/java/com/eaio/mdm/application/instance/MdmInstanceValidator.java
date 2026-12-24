package com.eaio.mdm.application.instance;

import java.math.BigDecimal;
import java.time.LocalDate;
import java.time.OffsetDateTime;
import java.time.format.DateTimeParseException;
import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.regex.Pattern;

import com.eaio.common.exception.BusinessException;
import com.eaio.common.json.JsonUtils;
import com.eaio.mdm.api.MdAttrDataType;
import com.eaio.mdm.api.MdmErrorCode;
import com.eaio.mdm.application.config.MdmAttributeValidator;
import com.eaio.mdm.domain.config.MdAttribute;

public final class MdmInstanceValidator {

    public static final String MASK = "******";
    private static final Pattern INTEGER = Pattern.compile("^-?\\d+$");
    private static final Pattern DECIMAL = Pattern.compile("^-?\\d+(\\.\\d+)?$");
    private static final Pattern REF = Pattern.compile("^\\d+$");
    private static final Pattern NORMALIZE_PUNCT = Pattern.compile("[\\s\\p{P}\\p{S}]");
    private static final Pattern WHITESPACE = Pattern.compile("\\s+");

    private MdmInstanceValidator() {
    }

    @FunctionalInterface
    public interface RefChecker {
        boolean exists(String refTypeCode, long targetId);
    }

    public static String normalizeName(String name) {
        String value = name == null ? "" : name;
        return NORMALIZE_PUNCT.matcher(java.text.Normalizer.normalize(value, java.text.Normalizer.Form.NFKC).trim()
                .toLowerCase()).replaceAll("");
    }

    public static String normalizeUniqueValue(MdAttrDataType dataType, Object value) {
        if (value == null) {
            return "";
        }
        return switch (dataType) {
            case NUMBER, DECIMAL -> new BigDecimal(value.toString()).stripTrailingZeros().toPlainString();
            case BOOL -> Boolean.toString((Boolean) value);
            case JSON -> JsonUtils.toJson(value);
            default -> WHITESPACE.matcher(java.text.Normalizer.normalize(value.toString(),
                    java.text.Normalizer.Form.NFKC).trim().toLowerCase()).replaceAll(" ");
        };
    }

    public static Map<String, Object> validate(List<MdAttribute> definitions, Map<String, Object> input,
            RefChecker refChecker, boolean applyDefaults) {
        Map<String, MdAttribute> enabled = new LinkedHashMap<>();
        for (MdAttribute def : definitions) {
            if ("ENABLED".equals(def.getStatus())) {
                enabled.put(def.getAttrCode(), def);
            }
        }
        Map<String, Object> provided = input == null ? Map.of() : input;
        List<Map<String, Object>> errors = new ArrayList<>();
        for (String key : provided.keySet()) {
            if (!enabled.containsKey(key)) {
                errors.add(error(key, MdmErrorCode.MDM_ATTRIBUTE_UNKNOWN));
            }
        }
        Map<String, Object> normalized = new LinkedHashMap<>();
        for (MdAttribute def : enabled.values()) {
            String attrCode = def.getAttrCode();
            Object raw = provided.get(attrCode);
            if ((raw == null || (raw instanceof String s && s.isEmpty())) && applyDefaults
                    && def.getDefaultValue() != null && !def.getDefaultValue().isEmpty()) {
                raw = parseDefault(MdAttrDataType.valueOf(def.getDataType()), def.getDefaultValue());
            }
            if (raw == null || (raw instanceof String s && s.isEmpty())) {
                if (Boolean.TRUE.equals(def.getRequired())) {
                    errors.add(error(attrCode, MdmErrorCode.MDM_ATTRIBUTE_REQUIRED_MISSING));
                }
                continue;
            }
            MdAttrDataType dataType = MdAttrDataType.valueOf(def.getDataType());
            Object value;
            try {
                value = parseValue(dataType, raw);
            } catch (RuntimeException e) {
                errors.add(error(attrCode, MdmErrorCode.MDM_ATTRIBUTE_TYPE_MISMATCH));
                continue;
            }
            Map<String, Object> config = def.getValidation() == null ? Map.of()
                    : JsonUtils.toMap(def.getValidation());
            try {
                MdmAttributeValidator.validateDefaultValue(dataType, config, ruleInput(dataType, value));
            } catch (BusinessException e) {
                errors.add(error(attrCode, MdmErrorCode.MDM_ATTRIBUTE_VALUE_INVALID));
                continue;
            }
            if (dataType == MdAttrDataType.REF) {
                String refTypeCode = config.get("refTypeCode") instanceof String s ? s : null;
                if (refTypeCode == null || refChecker == null
                        || !refChecker.exists(refTypeCode, Long.parseLong(value.toString()))) {
                    errors.add(error(attrCode, MdmErrorCode.MDM_ATTRIBUTE_REF_INVALID));
                    continue;
                }
            }
            normalized.put(attrCode, value);
        }
        if (!errors.isEmpty()) {
            StringBuilder summary = new StringBuilder("实例校验失败");
            for (Map<String, Object> item : errors) {
                summary.append("; ").append(item.get("attrCode")).append(": ").append(item.get("message"));
            }
            throw new BusinessException(MdmErrorCode.MDM_INSTANCE_VALIDATION_FAILED, summary.toString(), errors);
        }
        return normalized;
    }

    public static Map<String, Object> mask(Map<String, Object> attrs, List<MdAttribute> definitions) {
        if (attrs == null) {
            return Map.of();
        }
        Set<String> sensitive = new LinkedHashSet<>();
        for (MdAttribute def : definitions) {
            if (Boolean.TRUE.equals(def.getSensitive())) {
                sensitive.add(def.getAttrCode());
            }
        }
        Map<String, Object> masked = new LinkedHashMap<>();
        for (Map.Entry<String, Object> entry : attrs.entrySet()) {
            if (sensitive.contains(entry.getKey()) && entry.getValue() != null) {
                masked.put(entry.getKey(), MASK);
            } else {
                masked.put(entry.getKey(), entry.getValue());
            }
        }
        return masked;
    }

    private static Object parseDefault(MdAttrDataType dataType, String value) {
        return switch (dataType) {
            case NUMBER -> Long.parseLong(value);
            case DECIMAL -> new BigDecimal(value);
            case BOOL -> Boolean.parseBoolean(value);
            case JSON -> {
                Object parsed = JsonUtils.toMap(value);
                yield parsed == null ? JsonUtils.toList(value) : parsed;
            }
            default -> value;
        };
    }

    private static Object parseValue(MdAttrDataType dataType, Object raw) {
        switch (dataType) {
            case STRING, TEXT, ENUM -> {
                if (!(raw instanceof String s)) {
                    throw invalid();
                }
                return s;
            }
            case NUMBER -> {
                if (raw instanceof Number number && !(raw instanceof Boolean)) {
                    String text = number.toString();
                    if (!INTEGER.matcher(text).matches()) {
                        throw invalid();
                    }
                    return Long.parseLong(text);
                }
                if (raw instanceof String s && INTEGER.matcher(s).matches()) {
                    return Long.parseLong(s);
                }
                throw invalid();
            }
            case DECIMAL -> {
                if (raw instanceof Number number && !(raw instanceof Boolean)) {
                    return new BigDecimal(number.toString());
                }
                if (raw instanceof String s && DECIMAL.matcher(s).matches()) {
                    return new BigDecimal(s);
                }
                throw invalid();
            }
            case DATE -> {
                if (!(raw instanceof String s)) {
                    throw invalid();
                }
                try {
                    return LocalDate.parse(s).toString();
                } catch (DateTimeParseException e) {
                    throw invalid();
                }
            }
            case DATETIME -> {
                if (!(raw instanceof String s)) {
                    throw invalid();
                }
                try {
                    return OffsetDateTime.parse(s).toString();
                } catch (DateTimeParseException e) {
                    throw invalid();
                }
            }
            case BOOL -> {
                if (raw instanceof Boolean b) {
                    return b;
                }
                if (raw instanceof String s && ("true".equalsIgnoreCase(s) || "false".equalsIgnoreCase(s))) {
                    return Boolean.parseBoolean(s);
                }
                throw invalid();
            }
            case REF -> {
                String s = raw instanceof String str ? str : raw instanceof Number num ? num.toString() : null;
                if (s == null || !REF.matcher(s).matches()) {
                    throw invalid();
                }
                return s;
            }
            case JSON -> {
                if (raw instanceof Map<?, ?> || raw instanceof List<?>) {
                    return raw;
                }
                if (raw instanceof String s) {
                    try {
                        Object map = JsonUtils.toMap(s);
                        if (map != null) {
                            return map;
                        }
                        return JsonUtils.toList(s);
                    } catch (RuntimeException e) {
                        throw invalid();
                    }
                }
                throw invalid();
            }
            default -> throw invalid();
        }
    }

    private static String ruleInput(MdAttrDataType dataType, Object value) {
        return switch (dataType) {
            case NUMBER, DECIMAL -> value.toString();
            case BOOL -> value.toString();
            case JSON -> JsonUtils.toJson(value);
            default -> value.toString();
        };
    }

    private static RuntimeException invalid() {
        return new IllegalArgumentException("属性类型不匹配");
    }

    private static Map<String, Object> error(String attrCode, MdmErrorCode code) {
        Map<String, Object> item = new LinkedHashMap<>();
        item.put("attrCode", attrCode);
        item.put("code", code.getCode());
        item.put("message", code.getMessage());
        return item;
    }
}
