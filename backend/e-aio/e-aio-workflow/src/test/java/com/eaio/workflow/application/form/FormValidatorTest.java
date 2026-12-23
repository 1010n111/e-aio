package com.eaio.workflow.application.form;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.junit.jupiter.api.Assertions.assertTimeoutPreemptively;

import java.time.Duration;
import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

import com.eaio.common.exception.BusinessException;
import com.eaio.workflow.api.dto.FormValidationResult;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;

class FormValidatorTest {

    private final FormValidator validator = new FormValidator();

    private Map<String, Object> validSchema() {
        Map<String, Object> properties = new LinkedHashMap<>();
        properties.put("amount", Map.of("type", "number", "minimum", 0, "maximum", 1000));
        properties.put("count", Map.of("type", "integer"));
        properties.put("memo", Map.of("type", "string", "minLength", 2, "maxLength", 10));
        properties.put("kind", Map.of("type", "string", "enum", List.of("A", "B")));
        properties.put("day", Map.of("type", "date"));
        properties.put("at", Map.of("type", "string", "format", "date-time"));
        properties.put("tags", Map.of("type", "array", "items", Map.of("type", "string")));
        Map<String, Object> schema = new LinkedHashMap<>();
        schema.put("type", "object");
        schema.put("required", List.of("amount", "memo"));
        schema.put("properties", properties);
        return schema;
    }

    @Test
    @DisplayName("合法白名单 Schema 与 uiSchema 通过校验")
    void validSchemaAccepted() {
        validator.validateSchema(validSchema());
        validator.validateUiSchema(Map.of("sections", List.of(Map.of("title", "基础",
                "fields", List.of(Map.of("field", "amount", "widget", "number", "span", 12))))));
    }

    @Test
    @DisplayName("Schema 含未知关键字返回 23015")
    void unknownKeywordRejected() {
        Map<String, Object> schema = validSchema();
        schema.put("$ref", "#/defs");
        assertThatThrownBy(() -> validator.validateSchema(schema))
                .isInstanceOf(BusinessException.class)
                .hasMessageContaining("$ref")
                .extracting(e -> ((BusinessException) e).getCode())
                .isEqualTo(23015);
    }

    @Test
    @DisplayName("顶层必须是 object 且属性必须声明 type")
    void topLevelMustBeObject() {
        assertThatThrownBy(() -> validator.validateSchema(Map.of("type", "string")))
                .isInstanceOf(BusinessException.class)
                .hasMessageContaining("object");
        Map<String, Object> schema = new LinkedHashMap<>();
        schema.put("type", "object");
        schema.put("properties", Map.of("amount", Map.of("minimum", 1)));
        assertThatThrownBy(() -> validator.validateSchema(schema))
                .isInstanceOf(BusinessException.class)
                .extracting(e -> ((BusinessException) e).getCode())
                .isEqualTo(23015);
    }

    @Test
    @DisplayName("非法 pattern 与未知关键字返回明确错误")
    void invalidPatternRejected() {
        Map<String, Object> schema = new LinkedHashMap<>();
        schema.put("type", "object");
        schema.put("properties", Map.of("code", Map.of("type", "string", "pattern", "[")));
        assertThatThrownBy(() -> validator.validateSchema(schema))
                .isInstanceOf(BusinessException.class)
                .extracting(e -> ((BusinessException) e).getCode())
                .isEqualTo(23015);
    }

    @Test
    @DisplayName("uiSchema widget 必须在白名单内")
    void invalidWidgetRejected() {
        Map<String, Object> ui = Map.of("sections", List.of(Map.of("fields",
                List.of(Map.of("field", "amount", "widget", "markdown")))));
        assertThatThrownBy(() -> validator.validateUiSchema(ui))
                .isInstanceOf(BusinessException.class)
                .hasMessageContaining("markdown");
    }

    @Test
    @DisplayName("合法数据通过校验")
    void validDataAccepted() {
        Map<String, Object> data = new LinkedHashMap<>();
        data.put("amount", 12.5);
        data.put("count", 3);
        data.put("memo", "hello");
        data.put("kind", "A");
        data.put("day", "2026-12-22");
        data.put("at", "2026-12-22T10:00:00+08:00");
        data.put("tags", List.of("x", "y"));
        FormValidationResult result = validator.validateData(validSchema(), data);
        assertThat(result.valid()).isTrue();
        assertThat(result.errors()).isEmpty();
    }

    @Test
    @DisplayName("必填、未知字段、类型、枚举、长度与区间错误逐项输出")
    void invalidDataReportsFieldErrors() {
        Map<String, Object> data = new LinkedHashMap<>();
        data.put("amount", -1);
        data.put("count", 1.5);
        data.put("memo", "x");
        data.put("kind", "C");
        data.put("day", "2026/12/22");
        data.put("at", "not-a-time");
        data.put("tags", List.of("ok", 2));
        data.put("extra", "boom");
        FormValidationResult result = validator.validateData(validSchema(), data);
        assertThat(result.valid()).isFalse();
        List<String> fields = new ArrayList<>();
        result.errors().forEach(e -> fields.add(e.field()));
        assertThat(fields).contains("amount", "count", "memo", "kind", "day", "at", "tags[1]", "extra");
    }

    @Test
    @DisplayName("缺失必填字段与类型不符返回字段错误")
    void missingAndWrongType() {
        Map<String, Object> data = new LinkedHashMap<>();
        data.put("amount", "12");
        data.put("kind", "A");
        FormValidationResult result = validator.validateData(validSchema(), data);
        assertThat(result.valid()).isFalse();
        assertThat(result.errors()).extracting("field").contains("amount", "memo");
    }

    @Test
    @DisplayName("字符串长度、正则与数值区间生效")
    void lengthPatternRangeEnforced() {
        Map<String, Object> schema = new LinkedHashMap<>();
        schema.put("type", "object");
        schema.put("properties", Map.of(
                "code", Map.of("type", "string", "minLength", 2, "maxLength", 4, "pattern", "^[A-Z]+$"),
                "rate", Map.of("type", "number", "minimum", 1, "maximum", 5)));
        FormValidationResult bad = validator.validateData(schema, Map.of("code", "aa", "rate", 9));
        assertThat(bad.errors()).extracting("field").contains("code", "rate");
        FormValidationResult good = validator.validateData(schema, Map.of("code", "ABCD", "rate", 2.5));
        assertThat(good.valid()).isTrue();
    }

    @Test
    @DisplayName("pattern 超过 200 字符拒绝")
    void tooLongPatternRejected() {
        Map<String, Object> schema = new LinkedHashMap<>();
        schema.put("type", "object");
        schema.put("properties", Map.of("code",
                Map.of("type", "string", "pattern", "a".repeat(201))));
        assertThatThrownBy(() -> validator.validateSchema(schema))
                .isInstanceOf(BusinessException.class)
                .extracting(e -> ((BusinessException) e).getCode())
                .isEqualTo(23015);
    }

    @Test
    @DisplayName("单字段值超过 64KB 拒绝")
    void oversizedFieldValueRejected() {
        Map<String, Object> schema = new LinkedHashMap<>();
        schema.put("type", "object");
        schema.put("properties", Map.of("memo", Map.of("type", "string")));
        FormValidationResult tooBig = validator.validateData(schema,
                Map.of("memo", "a".repeat(64 * 1024 + 1)));
        assertThat(tooBig.valid()).isFalse();
        assertThat(tooBig.errors()).extracting("field").contains("memo");
        FormValidationResult atLimit = validator.validateData(schema,
                Map.of("memo", "a".repeat(64 * 1024)));
        assertThat(atLimit.valid()).isTrue();
    }

    @Test
    @DisplayName("灾难性回溯正则在有限步数内失败")
    void catastrophicRegexFailsWithinBudget() {
        Map<String, Object> schema = new LinkedHashMap<>();
        schema.put("type", "object");
        schema.put("properties", Map.of("memo",
                Map.of("type", "string", "pattern", "(a+)+$")));
        FormValidationResult result = assertTimeoutPreemptively(Duration.ofSeconds(2),
                () -> validator.validateData(schema, Map.of("memo", "a".repeat(40) + "!")));
        assertThat(result.valid()).isFalse();
        assertThat(result.errors()).extracting("field").contains("memo");
    }
}
