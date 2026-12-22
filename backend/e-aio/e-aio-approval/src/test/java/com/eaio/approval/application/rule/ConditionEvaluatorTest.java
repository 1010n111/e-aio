package com.eaio.approval.application.rule;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import java.util.List;
import java.util.Map;

import ch.qos.logback.classic.Level;
import ch.qos.logback.classic.Logger;
import ch.qos.logback.classic.spi.ILoggingEvent;
import ch.qos.logback.core.read.ListAppender;
import com.eaio.common.exception.BusinessException;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.slf4j.LoggerFactory;

class ConditionEvaluatorTest {

    private static boolean eval(Map<String, Object> condition, Map<String, Object> variables) {
        return ConditionEvaluator.evaluate(condition, variables);
    }

    @Test
    @DisplayName("数值比较与区间判断保持既有语义")
    void evaluatesNumericComparisons() {
        Map<String, Object> vars = Map.of("amount", 100, "applicantLevel", 3, "orgId", 7);
        assertThat(eval(Map.of("field", "amount", "op", "GT", "value", 50), vars)).isTrue();
        assertThat(eval(Map.of("field", "amount", "op", "LE", "value", 100), vars)).isTrue();
        assertThat(eval(Map.of("field", "amount", "op", "BETWEEN", "value", List.of(50, 150)), vars)).isTrue();
        assertThat(eval(Map.of("field", "applicantLevel", "op", "IN", "value", List.of(2, 3)), vars)).isTrue();
        assertThat(eval(Map.of("all", List.of(
                Map.of("field", "amount", "op", "GE", "value", 100),
                Map.of("field", "orgId", "op", "EQ", "value", 7))), vars)).isTrue();
        assertThat(eval(Map.of("not", Map.of("field", "orgId", "op", "EQ", "value", 7)), vars)).isFalse();
    }

    @Test
    @DisplayName("缺失字段按 null 求值")
    void missingFieldTreatedAsNull() {
        Map<String, Object> vars = Map.of("amount", 100);
        assertThat(eval(Map.of("field", "orgId", "op", "IS_NULL"), vars)).isTrue();
        assertThat(eval(Map.of("field", "orgId", "op", "NOT_NULL"), vars)).isFalse();
        assertThat(eval(Map.of("field", "orgId", "op", "GT", "value", 1), vars)).isFalse();
        assertThat(eval(Map.of("field", "orgId", "op", "EQ", "value", 1), vars)).isFalse();
    }

    @Test
    @DisplayName("数值类型失配返回假并记 WARN")
    void numericMismatchIsFalseAndWarns() {
        Logger logger = (Logger) LoggerFactory.getLogger(ConditionEvaluator.class);
        ListAppender<ILoggingEvent> appender = new ListAppender<>();
        appender.start();
        logger.addAppender(appender);
        try {
            Map<String, Object> vars = Map.of("amount", 100);
            assertThat(eval(Map.of("field", "amount", "op", "GT", "value", "abc"), vars)).isFalse();
            assertThat(eval(Map.of("field", "amount", "op", "GE", "value", "abc"), vars)).isFalse();
            assertThat(eval(Map.of("field", "amount", "op", "LT", "value", "abc"), vars)).isFalse();
            assertThat(eval(Map.of("field", "amount", "op", "LE", "value", "abc"), vars)).isFalse();
            assertThat(eval(Map.of("field", "amount", "op", "BETWEEN", "value", List.of(1, "x")), vars)).isFalse();
            assertThat(eval(Map.of("field", "amount", "op", "BETWEEN", "value", List.of("x", 200)), vars))
                    .isFalse();
            assertThat(appender.list).anyMatch(event -> event.getLevel() == Level.WARN);
        } finally {
            logger.detachAppender(appender);
        }
    }

    @Test
    @DisplayName("非法条件在 validate 时拒绝")
    void validateRejectsIllegalOperator() {
        assertThatThrownBy(() -> ConditionEvaluator.validate(
                Map.of("field", "amount", "op", "BAD", "value", 1)))
                .isInstanceOf(BusinessException.class)
                .hasMessageContaining("运算符");
    }
}
