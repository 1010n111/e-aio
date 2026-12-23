package com.eaio.workflow.application.definition;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import java.util.HashMap;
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

    private static Map<String, Object> vars() {
        Map<String, Object> variables = new HashMap<>();
        variables.put("amount", 60000);
        variables.put("days", 3);
        variables.put("reason", "travel");
        variables.put("level", 4);
        variables.put("flag", true);
        variables.put("tags", List.of("a", "b"));
        variables.put("empty", null);
        return variables;
    }

    @Test
    @DisplayName("all 与 any 组合按逻辑求值")
    void evaluatesAllAndAny() {
        Map<String, Object> variables = vars();
        assertThat(ConditionEvaluator.evaluate(
                "{\"all\":[{\"field\":\"amount\",\"op\":\"GE\",\"value\":50000},"
                        + "{\"field\":\"reason\",\"op\":\"EQ\",\"value\":\"travel\"}]}",
                variables)).isTrue();
        assertThat(ConditionEvaluator.evaluate(
                "{\"all\":[{\"field\":\"amount\",\"op\":\"LT\",\"value\":1},"
                        + "{\"field\":\"days\",\"op\":\"GT\",\"value\":1}]}",
                variables)).isFalse();
        assertThat(ConditionEvaluator.evaluate(
                "{\"any\":[{\"field\":\"amount\",\"op\":\"LT\",\"value\":1},"
                        + "{\"field\":\"days\",\"op\":\"EQ\",\"value\":3}]}",
                variables)).isTrue();
        assertThat(ConditionEvaluator.evaluate(
                "{\"any\":[{\"field\":\"amount\",\"op\":\"LT\",\"value\":1},"
                        + "{\"field\":\"days\",\"op\":\"GT\",\"value\":9}]}",
                variables)).isFalse();
    }

    @Test
    @DisplayName("not 对子条件取反并支持嵌套")
    void evaluatesNotAndNestedGroups() {
        Map<String, Object> variables = vars();
        assertThat(ConditionEvaluator.evaluate(
                "{\"not\":{\"field\":\"reason\",\"op\":\"EQ\",\"value\":\"travel\"}}", variables)).isFalse();
        assertThat(ConditionEvaluator.evaluate(
                "{\"all\":[{\"any\":[{\"field\":\"days\",\"op\":\"LE\",\"value\":5},"
                        + "{\"field\":\"level\",\"op\":\"EQ\",\"value\":9}]},"
                        + "{\"not\":{\"field\":\"flag\",\"op\":\"EQ\",\"value\":false}}]}",
                variables)).isTrue();
    }

    @Test
    @DisplayName("比较运算符覆盖 EQ/NE/GT/GE/LT/LE/BETWEEN")
    void evaluatesComparisons() {
        Map<String, Object> variables = vars();
        assertThat(eval("{\"field\":\"amount\",\"op\":\"EQ\",\"value\":60000}", variables)).isTrue();
        assertThat(eval("{\"field\":\"amount\",\"op\":\"NE\",\"value\":1}", variables)).isTrue();
        assertThat(eval("{\"field\":\"amount\",\"op\":\"GT\",\"value\":59999}", variables)).isTrue();
        assertThat(eval("{\"field\":\"amount\",\"op\":\"GE\",\"value\":60000}", variables)).isTrue();
        assertThat(eval("{\"field\":\"amount\",\"op\":\"LT\",\"value\":60001}", variables)).isTrue();
        assertThat(eval("{\"field\":\"amount\",\"op\":\"LE\",\"value\":60000}", variables)).isTrue();
        assertThat(eval("{\"field\":\"amount\",\"op\":\"BETWEEN\",\"value\":[50000,70000]}", variables)).isTrue();
        assertThat(eval("{\"field\":\"amount\",\"op\":\"BETWEEN\",\"min\":50000,\"max\":70000}", variables)).isTrue();
        assertThat(eval("{\"field\":\"reason\",\"op\":\"EQ\",\"value\":\"travel\"}", variables)).isTrue();
    }

    @Test
    @DisplayName("IN/NOT_IN/CONTAINS 与空值运算符")
    void evaluatesMembershipAndNull() {
        Map<String, Object> variables = vars();
        assertThat(eval("{\"field\":\"level\",\"op\":\"IN\",\"value\":[3,4]}", variables)).isTrue();
        assertThat(eval("{\"field\":\"level\",\"op\":\"NOT_IN\",\"value\":[1,2]}", variables)).isTrue();
        assertThat(eval("{\"field\":\"reason\",\"op\":\"CONTAINS\",\"value\":\"rav\"}", variables)).isTrue();
        assertThat(eval("{\"field\":\"tags\",\"op\":\"CONTAINS\",\"value\":\"a\"}", variables)).isTrue();
        assertThat(eval("{\"field\":\"empty\",\"op\":\"IS_NULL\"}", variables)).isTrue();
        assertThat(eval("{\"field\":\"empty\",\"op\":\"NOT_NULL\"}", variables)).isFalse();
        assertThat(eval("{\"field\":\"reason\",\"op\":\"NOT_NULL\"}", variables)).isTrue();
    }

    @Test
    @DisplayName("变量缺失按 null 处理：IS_NULL 为真其余为假")
    void missingVariableBehaviour() {
        Map<String, Object> variables = vars();
        assertThat(eval("{\"field\":\"absent\",\"op\":\"IS_NULL\"}", variables)).isTrue();
        assertThat(eval("{\"field\":\"absent\",\"op\":\"NOT_NULL\"}", variables)).isFalse();
        assertThat(eval("{\"field\":\"absent\",\"op\":\"EQ\",\"value\":\"x\"}", variables)).isFalse();
        assertThat(eval("{\"field\":\"absent\",\"op\":\"NE\",\"value\":\"x\"}", variables)).isFalse();
        assertThat(eval("{\"field\":\"absent\",\"op\":\"GT\",\"value\":0}", variables)).isFalse();
        assertThat(eval("{\"field\":\"absent\",\"op\":\"BETWEEN\",\"value\":[0,10]}", variables)).isFalse();
        assertThat(eval("{\"field\":\"absent\",\"op\":\"NOT_IN\",\"value\":[1,2]}", variables)).isFalse();
        assertThat(eval("{\"field\":\"absent\",\"op\":\"CONTAINS\",\"value\":\"x\"}", variables)).isFalse();
        assertThat(eval(
                "{\"all\":[{\"field\":\"amount\",\"op\":\"GT\",\"value\":0},"
                        + "{\"field\":\"absent\",\"op\":\"EQ\",\"value\":1}]}",
                variables)).isFalse();
    }

    @Test
    @DisplayName("非法条件 JSON 与非法结构报条件错误")
    void invalidConditionStructure() {
        Map<String, Object> variables = vars();
        assertThatThrownBy(() -> ConditionEvaluator.evaluate("not-json", variables))
                .isInstanceOf(BusinessException.class)
                .satisfies(ex -> assertThat(((BusinessException) ex).getCode()).isEqualTo(23018));
        assertThatThrownBy(() -> eval("{\"all\":[]}", variables))
                .isInstanceOf(BusinessException.class)
                .satisfies(ex -> assertThat(((BusinessException) ex).getCode()).isEqualTo(23018));
        assertThatThrownBy(() -> eval("{\"all\":[{\"field\":\"amount\",\"op\":\"GT\",\"value\":1}],\"any\":[]}", variables))
                .isInstanceOf(BusinessException.class)
                .hasMessageContaining("同时");
        assertThatThrownBy(() -> eval("{\"field\":\"amount\",\"op\":\"BAD\",\"value\":1}", variables))
                .isInstanceOf(BusinessException.class)
                .hasMessageContaining("运算符");
    }

    @Test
    @DisplayName("数值类型不兼容的比较求值为假并记 WARN")
    void incompatibleComparisonIsFalse() {
        Logger logger = (Logger) LoggerFactory.getLogger(ConditionEvaluator.class);
        ListAppender<ILoggingEvent> appender = new ListAppender<>();
        appender.start();
        logger.addAppender(appender);
        try {
            Map<String, Object> variables = vars();
            assertThat(eval("{\"field\":\"reason\",\"op\":\"GT\",\"value\":1}", variables)).isFalse();
            assertThat(eval("{\"field\":\"reason\",\"op\":\"GE\",\"value\":1}", variables)).isFalse();
            assertThat(eval("{\"field\":\"reason\",\"op\":\"LT\",\"value\":1}", variables)).isFalse();
            assertThat(eval("{\"field\":\"reason\",\"op\":\"LE\",\"value\":1}", variables)).isFalse();
            assertThat(eval("{\"field\":\"reason\",\"op\":\"GT\",\"value\":\"abc\"}", variables)).isFalse();
            assertThat(eval("{\"field\":\"amount\",\"op\":\"GT\",\"value\":\"60000\"}", variables)).isFalse();
            assertThat(eval("{\"field\":\"amount\",\"op\":\"BETWEEN\",\"value\":[50000,\"x\"]}", variables))
                    .isFalse();
            assertThat(eval("{\"field\":\"reason\",\"op\":\"EQ\",\"value\":1}", variables)).isFalse();
            assertThat(appender.list).anyMatch(event -> event.getLevel() == Level.WARN);
        } finally {
            logger.detachAppender(appender);
        }
    }

    private boolean eval(String json, Map<String, Object> vars) {
        return ConditionEvaluator.evaluate(json, vars);
    }
}
