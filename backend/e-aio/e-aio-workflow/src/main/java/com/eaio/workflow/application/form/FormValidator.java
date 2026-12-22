package com.eaio.workflow.application.form;

import java.math.BigDecimal;
import java.nio.charset.StandardCharsets;
import java.time.Instant;
import java.time.LocalDate;
import java.time.LocalDateTime;
import java.time.OffsetDateTime;
import java.time.format.DateTimeFormatter;
import java.time.format.DateTimeParseException;
import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Objects;
import java.util.Set;
import java.util.regex.Pattern;
import java.util.regex.PatternSyntaxException;

import com.eaio.common.exception.BusinessException;
import com.eaio.common.json.JsonUtils;
import com.eaio.workflow.api.WorkflowErrorCode;
import com.eaio.workflow.api.dto.FormFieldError;
import com.eaio.workflow.api.dto.FormValidationResult;
import org.springframework.stereotype.Component;

@Component
public class FormValidator {

    private static final Set<String> TYPES = Set.of(
            "object", "string", "number", "integer", "boolean", "array", "date");
    private static final Set<String> KEYWORDS = Set.of(
            "type", "properties", "required", "enum", "minimum", "maximum",
            "minLength", "maxLength", "pattern", "format", "items", "default",
            "readOnly", "title", "description");
    private static final Set<String> FORMATS = Set.of("date", "date-time");
    private static final Set<String> WIDGETS = Set.of(
            "text", "textarea", "number", "select", "radio", "checkbox", "date", "datetime", "switch");
    private static final Pattern DATE_PATTERN = Pattern.compile("\\d{4}-\\d{2}-\\d{2}");
    private static final int MAX_PATTERN_LENGTH = 200;
    private static final int MAX_FIELD_VALUE_BYTES = 64 * 1024;
    private static final long MIN_REGEX_STEPS = 1_000_000L;

    public void validateSchema(Map<String, Object> schema) {
        if (schema == null) {
            throw invalidSchema("表单 Schema 不能为空");
        }
        validateSchemaNode(schema, "$", true);
    }

    public void validateUiSchema(Map<String, Object> uiSchema) {
        if (uiSchema == null) {
            return;
        }
        for (String key : uiSchema.keySet()) {
            if (!"sections".equals(key)) {
                throw invalidSchema("uiSchema 不支持的关键字: " + key);
            }
        }
        Object sections = uiSchema.get("sections");
        if (sections == null) {
            return;
        }
        if (!(sections instanceof List<?> list)) {
            throw invalidSchema("uiSchema.sections 必须为数组");
        }
        for (int i = 0; i < list.size(); i++) {
            String path = "uiSchema.sections[" + i + "]";
            if (!(list.get(i) instanceof Map<?, ?> section)) {
                throw invalidSchema(path + " 必须为对象");
            }
            for (Object key : section.keySet()) {
                if (!"title".equals(key) && !"fields".equals(key)) {
                    throw invalidSchema(path + " 不支持的关键字: " + key);
                }
            }
            if (section.containsKey("title") && !(section.get("title") instanceof String)) {
                throw invalidSchema(path + ".title 必须为字符串");
            }
            Object fields = section.get("fields");
            if (fields == null) {
                continue;
            }
            if (!(fields instanceof List<?> fieldList)) {
                throw invalidSchema(path + ".fields 必须为数组");
            }
            for (int j = 0; j < fieldList.size(); j++) {
                String fieldPath = path + ".fields[" + j + "]";
                if (!(fieldList.get(j) instanceof Map<?, ?> field)) {
                    throw invalidSchema(fieldPath + " 必须为对象");
                }
                for (Object key : field.keySet()) {
                    if (!Set.of("field", "widget", "span", "placeholder").contains(String.valueOf(key))) {
                        throw invalidSchema(fieldPath + " 不支持的关键字: " + key);
                    }
                }
                if (!(field.get("field") instanceof String name) || name.isBlank()) {
                    throw invalidSchema(fieldPath + ".field 必须为非空字符串");
                }
                Object widget = field.get("widget");
                if (widget != null && !(widget instanceof String w && WIDGETS.contains(w))) {
                    throw invalidSchema(fieldPath + ".widget 非法: " + widget);
                }
                Object span = field.get("span");
                if (span != null && (!(span instanceof Number n) || n.intValue() < 1 || n.intValue() > 24)) {
                    throw invalidSchema(fieldPath + ".span 必须为 1-24 的整数");
                }
                Object placeholder = field.get("placeholder");
                if (placeholder != null && !(placeholder instanceof String)) {
                    throw invalidSchema(fieldPath + ".placeholder 必须为字符串");
                }
            }
        }
    }

    public FormValidationResult validateData(Map<String, Object> schema, Map<String, Object> data) {
        List<FormFieldError> errors = new ArrayList<>();
        Map<String, Object> safeData = data == null ? Map.of() : data;
        Map<String, Map<String, Object>> properties = propertiesOf(schema);
        if (properties == null) {
            errors.add(new FormFieldError("$", "表单 Schema 顶层必须声明 properties 对象"));
            return new FormValidationResult(false, errors);
        }
        for (String key : safeData.keySet()) {
            if (!properties.containsKey(key)) {
                errors.add(new FormFieldError(key, "未声明的字段"));
            }
        }
        Set<String> required = requiredOf(schema);
        for (Map.Entry<String, Map<String, Object>> entry : properties.entrySet()) {
            String field = entry.getKey();
            Map<String, Object> propertySchema = entry.getValue();
            boolean present = safeData.containsKey(field);
            Object value = safeData.get(field);
            if (!present || value == null || (value instanceof String text && text.isBlank())) {
                if (required.contains(field)) {
                    errors.add(new FormFieldError(field, "必填"));
                }
                continue;
            }
            validateValue(field, propertySchema, value, errors);
        }
        return new FormValidationResult(errors.isEmpty(), errors);
    }

    private void validateSchemaNode(Map<String, Object> node, String path, boolean top) {
        for (String key : node.keySet()) {
            if (!KEYWORDS.contains(key)) {
                throw invalidSchema("不支持的 Schema 关键字: " + path + "." + key);
            }
        }
        Object typeValue = node.get("type");
        if (!(typeValue instanceof String type) || !TYPES.contains(type)) {
            throw invalidSchema(path + ".type 非法或缺失: " + typeValue);
        }
        if (top && !"object".equals(type)) {
            throw invalidSchema("表单 Schema 顶层必须 type=object");
        }
        Map<String, Map<String, Object>> properties = null;
        Object propertiesValue = node.get("properties");
        if (propertiesValue != null) {
            if (!"object".equals(type)) {
                throw invalidSchema(path + ".properties 仅允许用于 type=object");
            }
            if (!(propertiesValue instanceof Map<?, ?> map)) {
                throw invalidSchema(path + ".properties 必须为对象");
            }
            properties = new LinkedHashMap<>();
            for (Map.Entry<?, ?> entry : map.entrySet()) {
                if (!(entry.getKey() instanceof String name) || name.isBlank()) {
                    throw invalidSchema(path + ".properties 字段名必须为非空字符串");
                }
                if (!(entry.getValue() instanceof Map<?, ?> child)) {
                    throw invalidSchema(path + ".properties." + name + " 必须为对象");
                }
                Map<String, Object> childSchema = new LinkedHashMap<>();
                for (Map.Entry<?, ?> childEntry : child.entrySet()) {
                    childSchema.put(String.valueOf(childEntry.getKey()), childEntry.getValue());
                }
                validateSchemaNode(childSchema, path + ".properties." + name, false);
                properties.put(name, childSchema);
            }
        }
        Object requiredValue = node.get("required");
        if (requiredValue != null) {
            if (!(requiredValue instanceof List<?> requiredList)) {
                throw invalidSchema(path + ".required 必须为字符串数组");
            }
            for (Object item : requiredList) {
                if (!(item instanceof String field) || field.isBlank()) {
                    throw invalidSchema(path + ".required 元素必须为非空字符串");
                }
                if (properties != null && !properties.containsKey(field)) {
                    throw invalidSchema(path + ".required 引用了未声明字段: " + field);
                }
            }
        }
        Object enumValue = node.get("enum");
        if (enumValue != null) {
            if (!(enumValue instanceof List<?> enumList) || enumList.isEmpty()) {
                throw invalidSchema(path + ".enum 必须为非空数组");
            }
        }
        validateNumberBounds(node, path);
        validateLengthBounds(node, path);
        Object patternValue = node.get("pattern");
        if (patternValue != null) {
            if (!(patternValue instanceof String patternText)) {
                throw invalidSchema(path + ".pattern 必须为字符串");
            }
            if (patternText.length() > MAX_PATTERN_LENGTH) {
                throw invalidSchema(path + ".pattern 长度不能超过 " + MAX_PATTERN_LENGTH);
            }
            try {
                Pattern.compile(patternText);
            } catch (PatternSyntaxException ex) {
                throw invalidSchema(path + ".pattern 正则非法: " + ex.getDescription());
            }
        }
        Object formatValue = node.get("format");
        if (formatValue != null) {
            if (!(formatValue instanceof String format) || !FORMATS.contains(format)) {
                throw invalidSchema(path + ".format 仅支持 date/date-time: " + formatValue);
            }
            if (!"string".equals(type) && !"date".equals(type)) {
                throw invalidSchema(path + ".format 仅允许用于 string/date 类型");
            }
            if ("date".equals(type) && "date-time".equals(format)) {
                throw invalidSchema(path + ".type=date 不能使用 format=date-time");
            }
        }
        Object itemsValue = node.get("items");
        if (itemsValue != null) {
            if (!"array".equals(type)) {
                throw invalidSchema(path + ".items 仅允许用于 type=array");
            }
            if (!(itemsValue instanceof Map<?, ?> itemMap)) {
                throw invalidSchema(path + ".items 必须为对象");
            }
            Map<String, Object> itemSchema = new LinkedHashMap<>();
            for (Map.Entry<?, ?> entry : itemMap.entrySet()) {
                itemSchema.put(String.valueOf(entry.getKey()), entry.getValue());
            }
            validateSchemaNode(itemSchema, path + ".items", false);
        }
        if (node.containsKey("readOnly") && !(node.get("readOnly") instanceof Boolean)) {
            throw invalidSchema(path + ".readOnly 必须为布尔值");
        }
        if (node.containsKey("title") && !(node.get("title") instanceof String)) {
            throw invalidSchema(path + ".title 必须为字符串");
        }
        if (node.containsKey("description") && !(node.get("description") instanceof String)) {
            throw invalidSchema(path + ".description 必须为字符串");
        }
    }

    private void validateNumberBounds(Map<String, Object> node, String path) {
        Object minimum = node.get("minimum");
        Object maximum = node.get("maximum");
        if (minimum != null && !(minimum instanceof Number)) {
            throw invalidSchema(path + ".minimum 必须为数字");
        }
        if (maximum != null && !(maximum instanceof Number)) {
            throw invalidSchema(path + ".maximum 必须为数字");
        }
        if (minimum instanceof Number min && maximum instanceof Number max
                && toDecimal(min).compareTo(toDecimal(max)) > 0) {
            throw invalidSchema(path + ".minimum 不能大于 maximum");
        }
    }

    private void validateLengthBounds(Map<String, Object> node, String path) {
        Integer minLength = lengthValue(node.get("minLength"), path + ".minLength");
        Integer maxLength = lengthValue(node.get("maxLength"), path + ".maxLength");
        if (minLength != null && maxLength != null && minLength > maxLength) {
            throw invalidSchema(path + ".minLength 不能大于 maxLength");
        }
    }

    private Integer lengthValue(Object value, String path) {
        if (value == null) {
            return null;
        }
        if (!(value instanceof Number number) || number.intValue() < 0
                || number.doubleValue() != number.intValue()) {
            throw invalidSchema(path + " 必须为非负整数");
        }
        return number.intValue();
    }

    private void validateValue(String field, Map<String, Object> schema, Object value, List<FormFieldError> errors) {
        if (exceedsMaxValueSize(value)) {
            errors.add(new FormFieldError(field, "字段值长度不能超过 64KB"));
            return;
        }
        String type = (String) schema.get("type");
        if (!typeMatches(type, value)) {
            errors.add(new FormFieldError(field, typeMessage(type)));
            return;
        }
        Object enumValue = schema.get("enum");
        if (enumValue instanceof List<?> allowed && allowed.stream().noneMatch(candidate -> enumEquals(candidate, value))) {
            errors.add(new FormFieldError(field, "值不在可选范围内"));
            return;
        }
        String format = schema.get("format") instanceof String text ? text : null;
        if ("date-time".equals(format) && !isDateTime(value)) {
            errors.add(new FormFieldError(field, "日期时间格式应为 ISO-8601"));
            return;
        }
        if ("date".equals(format) && !isDate(value)) {
            errors.add(new FormFieldError(field, "日期格式应为 yyyy-MM-dd"));
            return;
        }
        if (value instanceof Number number) {
            BigDecimal decimal = toDecimal(number);
            if (schema.get("minimum") instanceof Number min && decimal.compareTo(toDecimal(min)) < 0) {
                errors.add(new FormFieldError(field, "不得小于 " + min));
            }
            if (schema.get("maximum") instanceof Number max && decimal.compareTo(toDecimal(max)) > 0) {
                errors.add(new FormFieldError(field, "不得大于 " + max));
            }
        }
        if (value instanceof String text) {
            if (schema.get("minLength") instanceof Number min && text.length() < min.intValue()) {
                errors.add(new FormFieldError(field, "长度不得小于 " + min));
            }
            if (schema.get("maxLength") instanceof Number max && text.length() > max.intValue()) {
                errors.add(new FormFieldError(field, "长度不得超过 " + max));
            }
            if (schema.get("pattern") instanceof String pattern
                    ) {
                try {
                    BoundedCharSequence bounded = new BoundedCharSequence(text,
                            Math.max(MIN_REGEX_STEPS, text.length() * 128L));
                    if (!Pattern.compile(pattern).matcher(bounded).find()) {
                        errors.add(new FormFieldError(field, "格式不符合要求"));
                    }
                } catch (RegexBudgetExceeded ex) {
                    errors.add(new FormFieldError(field, "格式校验超出复杂度限制"));
                }
            }
        }
        if (value instanceof List<?> list && schema.get("items") instanceof Map<?, ?> itemMap) {
            Map<String, Object> itemSchema = new LinkedHashMap<>();
            for (Map.Entry<?, ?> entry : itemMap.entrySet()) {
                itemSchema.put(String.valueOf(entry.getKey()), entry.getValue());
            }
            for (int i = 0; i < list.size(); i++) {
                Object element = list.get(i);
                if (element == null) {
                    errors.add(new FormFieldError(field + "[" + i + "]", "数组元素不能为空"));
                } else {
                    validateValue(field + "[" + i + "]", itemSchema, element, errors);
                }
            }
        }
    }

    private boolean typeMatches(String type, Object value) {
        if (type == null) {
            return true;
        }
        return switch (type) {
            case "object" -> value instanceof Map<?, ?>;
            case "string" -> value instanceof String;
            case "number" -> value instanceof Number;
            case "integer" -> value instanceof Number number && isIntegral(number);
            case "boolean" -> value instanceof Boolean;
            case "array" -> value instanceof List<?>;
            case "date" -> value instanceof String text && isDate(text);
            default -> false;
        };
    }

    private String typeMessage(String type) {
        if (type == null) {
            return "类型非法";
        }
        return switch (type) {
            case "object" -> "类型应为对象";
            case "string" -> "类型应为字符串";
            case "number" -> "类型应为数字";
            case "integer" -> "类型应为整数";
            case "boolean" -> "类型应为布尔值";
            case "array" -> "类型应为数组";
            case "date" -> "日期格式应为 yyyy-MM-dd";
            default -> "类型应为 " + type;
        };
    }

    private boolean isIntegral(Number number) {
        if (number instanceof Integer || number instanceof Long || number instanceof Short
                || number instanceof Byte || number instanceof java.math.BigInteger) {
            return true;
        }
        try {
            BigDecimal decimal = toDecimal(number);
            return decimal.stripTrailingZeros().scale() <= 0;
        } catch (NumberFormatException ex) {
            return false;
        }
    }

    private BigDecimal toDecimal(Number number) {
        if (number instanceof BigDecimal decimal) {
            return decimal;
        }
        try {
            return new BigDecimal(number.toString());
        } catch (NumberFormatException ex) {
            throw invalidSchema("非法数字: " + number);
        }
    }

    private boolean enumEquals(Object candidate, Object value) {
        if (candidate instanceof Number left && value instanceof Number right) {
            try {
                return toDecimal(left).compareTo(toDecimal(right)) == 0;
            } catch (BusinessException ex) {
                return false;
            }
        }
        return Objects.equals(candidate, value);
    }

    private boolean isDate(Object value) {
        if (!(value instanceof String text) || !DATE_PATTERN.matcher(text).matches()) {
            return false;
        }
        try {
            LocalDate.parse(text, DateTimeFormatter.ISO_LOCAL_DATE);
            return true;
        } catch (DateTimeParseException ex) {
            return false;
        }
    }

    private boolean isDateTime(Object value) {
        if (!(value instanceof String text)) {
            return false;
        }
        try {
            OffsetDateTime.parse(text, DateTimeFormatter.ISO_OFFSET_DATE_TIME);
            return true;
        } catch (DateTimeParseException ignored) {
            try {
                LocalDateTime.parse(text, DateTimeFormatter.ISO_LOCAL_DATE_TIME);
                return true;
            } catch (DateTimeParseException ignoredToo) {
                try {
                    Instant.parse(text);
                    return true;
                } catch (DateTimeParseException ex) {
                    return false;
                }
            }
        }
    }

    @SuppressWarnings("unchecked")
    private Map<String, Map<String, Object>> propertiesOf(Map<String, Object> schema) {
        if (schema == null || !(schema.get("properties") instanceof Map<?, ?> raw)) {
            return null;
        }
        Map<String, Map<String, Object>> result = new LinkedHashMap<>();
        for (Map.Entry<?, ?> entry : raw.entrySet()) {
            if (!(entry.getValue() instanceof Map<?, ?> property)) {
                return null;
            }
            Map<String, Object> propertySchema = new LinkedHashMap<>();
            for (Map.Entry<?, ?> item : property.entrySet()) {
                propertySchema.put(String.valueOf(item.getKey()), item.getValue());
            }
            result.put(String.valueOf(entry.getKey()), propertySchema);
        }
        return result;
    }

    private Set<String> requiredOf(Map<String, Object> schema) {
        if (schema == null || !(schema.get("required") instanceof List<?> list)) {
            return Set.of();
        }
        Set<String> result = new java.util.LinkedHashSet<>();
        for (Object item : list) {
            if (item instanceof String field) {
                result.add(field);
            }
        }
        return result;
    }

    private BusinessException invalidSchema(String message) {
        return new BusinessException(WorkflowErrorCode.WF_FORM_SCHEMA_INVALID, message);
    }

    private boolean exceedsMaxValueSize(Object value) {
        if (value == null) {
            return false;
        }
        if (value instanceof String text) {
            return text.getBytes(StandardCharsets.UTF_8).length > MAX_FIELD_VALUE_BYTES;
        }
        return JsonUtils.toJson(value).getBytes(StandardCharsets.UTF_8).length > MAX_FIELD_VALUE_BYTES;
    }

    private static final class RegexBudgetExceeded extends RuntimeException {
    }

    private static final class BoundedCharSequence implements CharSequence {

        private final CharSequence delegate;
        private final long maxSteps;
        private long steps;

        private BoundedCharSequence(CharSequence delegate, long maxSteps) {
            this.delegate = delegate;
            this.maxSteps = maxSteps;
        }

        @Override
        public int length() {
            return delegate.length();
        }

        @Override
        public char charAt(int index) {
            if (++steps > maxSteps) {
                throw new RegexBudgetExceeded();
            }
            return delegate.charAt(index);
        }

        @Override
        public CharSequence subSequence(int start, int end) {
            return new BoundedCharSequence(delegate.subSequence(start, end), maxSteps - steps);
        }

        @Override
        public String toString() {
            return delegate.toString();
        }
    }
}
