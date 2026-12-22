package com.eaio.workflow.application.instance;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import java.util.LinkedHashMap;
import java.util.Map;

import com.eaio.common.exception.BusinessException;
import com.eaio.workflow.domain.definition.ProcessDefinition;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;

class GatewayRouterTest {

    private static final String NS = "xmlns:bpmn=\"http://www.omg.org/spec/BPMN/20100524/MODEL\" "
            + "xmlns:eaio=\"http://eaio.io/schema/workflow\"";

    private static ProcessDefinition definition(String processBody) {
        ProcessDefinition definition = new ProcessDefinition();
        definition.setId(1L);
        definition.setDefKey("expense");
        definition.setBpmnXml("<bpmn:definitions " + NS + "><bpmn:process id=\"expense\" isExecutable=\"true\">"
                + processBody + "</bpmn:process></bpmn:definitions>");
        return definition;
    }

    private static String task(String id) {
        return "<bpmn:userTask id=\"" + id + "\" name=\"" + id + "\">"
                + "<bpmn:extensionElements><eaio:assignee type=\"INITIATOR\"/></bpmn:extensionElements>"
                + "</bpmn:userTask>";
    }

    private static String condFlow(String id, String source, String target, String conditionJson) {
        return "<bpmn:sequenceFlow id=\"" + id + "\" sourceRef=\"" + source + "\" targetRef=\"" + target + "\">"
                + "<bpmn:extensionElements><eaio:condition>" + conditionJson
                + "</eaio:condition></bpmn:extensionElements></bpmn:sequenceFlow>";
    }

    private static String flow(String id, String source, String target) {
        return "<bpmn:sequenceFlow id=\"" + id + "\" sourceRef=\"" + source + "\" targetRef=\"" + target + "\"/>";
    }

    private static ProcessDefinition exclusiveProcess(boolean withDefault) {
        return definition(
                "<bpmn:startEvent id=\"start\"/>"
                        + task("manager")
                        + "<bpmn:exclusiveGateway id=\"gw\"" + (withDefault ? " default=\"f_default\"" : "") + "/>"
                        + task("finance")
                        + "<bpmn:endEvent id=\"end\"/>"
                        + flow("f1", "start", "gw")
                        + condFlow("f_high", "gw", "finance", "{\"field\":\"amount\",\"op\":\"GE\",\"value\":50000}")
                        + (withDefault
                                ? flow("f_default", "gw", "manager")
                                : condFlow("f_low", "gw", "manager", "{\"field\":\"amount\",\"op\":\"LT\",\"value\":50000}"))
                        + flow("f2", "finance", "end")
                        + flow("f3", "manager", "end"));
    }

    @Test
    @DisplayName("排他网关按条件选择首个匹配分支并生成路由变量")
    void routesToFirstMatchingBranch() {
        Map<String, Object> variables = new LinkedHashMap<>();
        variables.put("amount", 80000);

        GatewayRouter.RouteResult result = GatewayRouter.routeFromStart(exclusiveProcess(true), variables);

        assertThat(result.variables()).containsEntry("__cond_gw", "finance");
        assertThat(result.decisions()).singleElement().satisfies(decision -> {
            assertThat(decision.gatewayKey()).isEqualTo("gw");
            assertThat(decision.targetNodeKey()).isEqualTo("finance");
            assertThat(decision.defaultBranch()).isFalse();
        });
    }

    @Test
    @DisplayName("无匹配条件时走默认分支并标记 defaultBranch")
    void routesToDefaultWhenNoConditionMatches() {
        Map<String, Object> variables = Map.of("amount", 10);

        GatewayRouter.RouteResult result = GatewayRouter.routeFromStart(exclusiveProcess(true), variables);

        assertThat(result.variables()).containsEntry("__cond_gw", "manager");
        assertThat(result.decisions()).singleElement().satisfies(decision -> {
            assertThat(decision.targetNodeKey()).isEqualTo("manager");
            assertThat(decision.defaultBranch()).isTrue();
        });
    }

    @Test
    @DisplayName("无默认分支且无匹配条件时报明确错误")
    void noMatchingBranchWithoutDefaultFails() {
        ProcessDefinition definition = definition(
                "<bpmn:startEvent id=\"start\"/>"
                        + "<bpmn:exclusiveGateway id=\"gw\"/>"
                        + task("finance")
                        + task("manager")
                        + "<bpmn:endEvent id=\"end\"/>"
                        + flow("f1", "start", "gw")
                        + condFlow("f_high", "gw", "finance", "{\"field\":\"amount\",\"op\":\"GE\",\"value\":50000}")
                        + condFlow("f_low", "gw", "manager", "{\"field\":\"amount\",\"op\":\"LT\",\"value\":0}")
                        + flow("f2", "finance", "end")
                        + flow("f3", "manager", "end"));
        Map<String, Object> variables = Map.of("amount", .10000);

        assertThatThrownBy(() -> GatewayRouter.routeFromStart(definition, variables))
                .isInstanceOf(BusinessException.class)
                .hasMessageContaining("无匹配分支")
                .satisfies(ex -> assertThat(((BusinessException) ex).getCode()).isEqualTo(23018));
    }

    @Test
    @DisplayName("条件变量缺失按假求值并回退默认分支")
    void missingVariableFallsBackToDefaultBranch() {
        GatewayRouter.RouteResult result = GatewayRouter.routeFromStart(exclusiveProcess(true), Map.of());

        assertThat(result.variables()).containsEntry("__cond_gw", "manager");
        assertThat(result.decisions()).singleElement().satisfies(decision -> {
            assertThat(decision.targetNodeKey()).isEqualTo("manager");
            assertThat(decision.defaultBranch()).isTrue();
        });
    }

    @Test
    @DisplayName("任务节点完成后从该节点继续路由后续网关")
    void routesAfterCompletedTask() {
        ProcessDefinition definition = definition(
                "<bpmn:startEvent id=\"start\"/>"
                        + task("first")
                        + "<bpmn:exclusiveGateway id=\"gw\" default=\"f_low\"/>"
                        + task("finance")
                        + "<bpmn:endEvent id=\"end\"/>"
                        + flow("f1", "start", "first")
                        + flow("f2", "first", "gw")
                        + condFlow("f_high", "gw", "finance", "{\"field\":\"amount\",\"op\":\"GE\",\"value\":50000}")
                        + flow("f_low", "gw", "end")
                        + flow("f3", "finance", "end"));

        GatewayRouter.RouteResult result = GatewayRouter.routeAfter(definition, "first", Map.of("amount", 90000));

        assertThat(result.variables()).containsEntry("__cond_gw", "finance");
    }

    @Test
    @DisplayName("并行网关遍历所有分支并分别计算分支内排他网关")
    void routesParallelBranches() {
        ProcessDefinition definition = definition(
                "<bpmn:startEvent id=\"start\"/>"
                        + "<bpmn:parallelGateway id=\"fork\"/>"
                        + "<bpmn:exclusiveGateway id=\"gwA\" default=\"fa_default\"/>"
                        + task("a")
                        + task("b")
                        + "<bpmn:parallelGateway id=\"join\"/>"
                        + "<bpmn:endEvent id=\"end\"/>"
                        + flow("f1", "start", "fork")
                        + flow("f2", "fork", "gwA")
                        + flow("f3", "fork", "b")
                        + condFlow("fa_high", "gwA", "a", "{\"field\":\"amount\",\"op\":\"GE\",\"value\":50000}")
                        + flow("fa_default", "gwA", "end")
                        + flow("f4", "a", "join")
                        + flow("f5", "b", "join")
                        + flow("f6", "join", "end"));

        GatewayRouter.RouteResult result = GatewayRouter.routeFromStart(definition, Map.of("amount", 90000));

        assertThat(result.variables()).containsEntry("__cond_gwA", "a");
        assertThat(result.decisions()).singleElement()
                .satisfies(decision -> assertThat(decision.targetNodeKey()).isEqualTo("a"));
    }

    @Test
    @DisplayName("条件按网关出边顺序求值，首个为真者生效")
    void evaluatesConditionsInOrder() {
        ProcessDefinition definition = definition(
                "<bpmn:startEvent id=\"start\"/>"
                        + "<bpmn:exclusiveGateway id=\"gw\" default=\"f_default\"/>"
                        + task("first")
                        + task("second")
                        + "<bpmn:endEvent id=\"end\"/>"
                        + flow("f1", "start", "gw")
                        + condFlow("c1", "gw", "first", "{\"field\":\"amount\",\"op\":\"GE\",\"value\":1}")
                        + condFlow("c2", "gw", "second", "{\"field\":\"amount\",\"op\":\"GE\",\"value\":1}")
                        + flow("f_default", "gw", "end")
                        + flow("f2", "first", "end")
                        + flow("f3", "second", "end"));

        GatewayRouter.RouteResult result = GatewayRouter.routeFromStart(definition, Map.of("amount", 5));

        assertThat(result.variables()).containsEntry("__cond_gw", "first");
    }
}
