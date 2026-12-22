package com.eaio.workflow.application.definition;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import java.util.List;
import java.util.Map;

import com.eaio.common.exception.BusinessException;
import com.eaio.workflow.application.definition.BpmnValidator.ValidatedDefinition;
import com.eaio.workflow.domain.definition.ProcessCondition;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;

class BpmnValidatorTest {

    private static final String NS = "xmlns:bpmn=\"http://www.omg.org/spec/BPMN/20100524/MODEL\" "
            + "xmlns:eaio=\"http://eaio.io/schema/workflow\"";

    private static final Map<String, Object> SCHEMA = Map.of(
            "type", "object",
            "properties", Map.of(
                    "amount", Map.of("type", "number"),
                    "days", Map.of("type", "integer"),
                    "reason", Map.of("type", "string")));

    private final BpmnValidator validator = new BpmnValidator();

    private static String process(String body) {
        return "<bpmn:definitions " + NS + "><bpmn:process id=\"expense\" isExecutable=\"true\">"
                + body + "</bpmn:process></bpmn:definitions>";
    }

    private static String conditionFlow(String id, String source, String target, String conditionJson) {
        return "<bpmn:sequenceFlow id=\"" + id + "\" sourceRef=\"" + source + "\" targetRef=\"" + target + "\">"
                + "<bpmn:extensionElements><eaio:condition>" + conditionJson
                + "</eaio:condition></bpmn:extensionElements></bpmn:sequenceFlow>";
    }

    private static String validXml() {
        return process(
                "<bpmn:startEvent id=\"start\"/>"
                + userTask("manager", "经理审批")
                + "<bpmn:exclusiveGateway id=\"gw\" default=\"f4\"/>"
                + userTask("finance", "财务审批")
                + "<bpmn:endEvent id=\"end\"/>"
                + "<bpmn:sequenceFlow id=\"f1\" sourceRef=\"start\" targetRef=\"manager\"/>"
                + "<bpmn:sequenceFlow id=\"f2\" sourceRef=\"manager\" targetRef=\"gw\"/>"
                + conditionFlow("f3", "gw", "finance",
                        "{\"field\":\"amount\",\"op\":\"GE\",\"value\":50000}")
                + "<bpmn:sequenceFlow id=\"f4\" sourceRef=\"gw\" targetRef=\"end\"/>"
                + "<bpmn:sequenceFlow id=\"f5\" sourceRef=\"finance\" targetRef=\"end\"/>");
    }

    private static String userTask(String id, String name) {
        return "<bpmn:userTask id=\"" + id + "\" name=\"" + name + "\">"
                + "<bpmn:extensionElements><eaio:assignee type=\"INITIATOR\"/></bpmn:extensionElements>"
                + "</bpmn:userTask>";
    }

    private static String userTaskWithTimeout(String id, String name, String timeout) {
        return "<bpmn:userTask id=\"" + id + "\" name=\"" + name + "\">"
                + "<bpmn:extensionElements><eaio:assignee type=\"INITIATOR\"/>" + timeout
                + "</bpmn:extensionElements></bpmn:userTask>";
    }

    private static String timeoutProcess(String timeout) {
        return process(
                "<bpmn:startEvent id=\"start\"/>"
                + userTaskWithTimeout("approve", "审批", timeout)
                + "<bpmn:endEvent id=\"end\"/>"
                + "<bpmn:sequenceFlow id=\"f1\" sourceRef=\"start\" targetRef=\"approve\"/>"
                + "<bpmn:sequenceFlow id=\"f2\" sourceRef=\"approve\" targetRef=\"end\"/>");
    }

    @Test
    @DisplayName("合法 BPMN 生成节点、条件与可部署 XML")
    void validatesValidProcess() {
        ValidatedDefinition result = validator.validate(validXml(), SCHEMA);

        assertThat(result.nodes()).extracting(n -> n.getNodeKey())
                .containsExactlyInAnyOrder("start", "manager", "gw", "finance", "end");
        assertThat(result.nodes()).filteredOn(n -> "manager".equals(n.getNodeKey())).singleElement()
                .satisfies(n -> assertThat(n.getAssigneeType()).isEqualTo("INITIATOR"));
        assertThat(result.conditions()).hasSize(2);
        assertThat(result.conditions()).filteredOn(ProcessCondition::getIsDefault).singleElement()
                .satisfies(c -> assertThat(c.getTargetNodeKey()).isEqualTo("end"));
        assertThat(result.deployXml()).contains("conditionExpression")
                .contains("__cond_gw == 'finance'")
                .contains("isExecutable=\"true\"")
                .doesNotContain("eaio:condition");
    }

    @Test
    @DisplayName("排他网关非默认出边缺少条件被拒绝")
    void rejectsMissingCondition() {
        String xml = process(
                "<bpmn:startEvent id=\"start\"/>"
                + "<bpmn:exclusiveGateway id=\"gw\" default=\"f3\"/>"
                + "<bpmn:endEvent id=\"end\"/>"
                + userTask("finance", "财务审批")
                + "<bpmn:sequenceFlow id=\"f1\" sourceRef=\"start\" targetRef=\"gw\"/>"
                + "<bpmn:sequenceFlow id=\"f2\" sourceRef=\"gw\" targetRef=\"finance\"/>"
                + "<bpmn:sequenceFlow id=\"f3\" sourceRef=\"gw\" targetRef=\"end\"/>"
                + "<bpmn:sequenceFlow id=\"f4\" sourceRef=\"finance\" targetRef=\"end\"/>");

        assertThatThrownBy(() -> validator.validate(xml, SCHEMA))
                .isInstanceOf(BusinessException.class)
                .hasMessageContaining("缺少条件");
    }

    @Test
    @DisplayName("条件引用未声明字段被拒绝")
    void rejectsUnknownConditionField() {
        String xml = validXml().replace("\"field\":\"amount\"", "\"field\":\"unknown\"");

        assertThatThrownBy(() -> validator.validate(xml, SCHEMA))
                .isInstanceOf(BusinessException.class)
                .hasMessageContaining("未在 variable_schema 中声明");
    }

    @Test
    @DisplayName("存在环路被拒绝")
    void rejectsCycle() {
        String xml = process(
                "<bpmn:startEvent id=\"start\"/>"
                + "<bpmn:parallelGateway id=\"g1\"/>"
                + "<bpmn:parallelGateway id=\"g2\"/>"
                + "<bpmn:endEvent id=\"end\"/>"
                + "<bpmn:sequenceFlow id=\"f1\" sourceRef=\"start\" targetRef=\"g1\"/>"
                + "<bpmn:sequenceFlow id=\"f2\" sourceRef=\"g1\" targetRef=\"g2\"/>"
                + "<bpmn:sequenceFlow id=\"f3\" sourceRef=\"g2\" targetRef=\"g1\"/>"
                + "<bpmn:sequenceFlow id=\"f4\" sourceRef=\"g2\" targetRef=\"end\"/>");

        assertThatThrownBy(() -> validator.validate(xml, SCHEMA))
                .isInstanceOf(BusinessException.class)
                .hasMessageContaining("环");
    }

    @Test
    @DisplayName("子流程内节点必须能走到子流程 endEvent")
    void rejectsUnreachableSubProcessEnd() {
        String xml = process(
                "<bpmn:startEvent id=\"start\"/>"
                + "<bpmn:subProcess id=\"sub\">"
                + userTask("inner", "子流程审批")
                + "<bpmn:endEvent id=\"innerEnd\"/>"
                + "</bpmn:subProcess>"
                + "<bpmn:endEvent id=\"end\"/>"
                + "<bpmn:sequenceFlow id=\"f1\" sourceRef=\"start\" targetRef=\"sub\"/>"
                + "<bpmn:sequenceFlow id=\"f2\" sourceRef=\"sub\" targetRef=\"end\"/>");

        assertThatThrownBy(() -> validator.validate(xml, SCHEMA))
                .isInstanceOf(BusinessException.class)
                .hasMessageContaining("无法到达");
    }

    @Test
    @DisplayName("节点 ID 字符集受限")
    void rejectsInvalidId() {
        String xml = process(
                "<bpmn:startEvent id=\"start\"/>"
                + userTask("bad id!", "非法")
                + "<bpmn:endEvent id=\"end\"/>"
                + "<bpmn:sequenceFlow id=\"f1\" sourceRef=\"start\" targetRef=\"bad id!\"/>"
                + "<bpmn:sequenceFlow id=\"f2\" sourceRef=\"bad id!\" targetRef=\"end\"/>");

        assertThatThrownBy(() -> validator.validate(xml, SCHEMA))
                .isInstanceOf(BusinessException.class)
                .hasMessageContaining("id 非法");
    }

    @Test
    @DisplayName("变量 schema 非法时被拒绝")
    void rejectsInvalidSchema() {
        assertThatThrownBy(() -> validator.validate(validXml(), Map.of("properties", List.of("x"))))
                .isInstanceOf(BusinessException.class);
    }

    @Test
    @DisplayName("not 条件与合法审批人配置可通过校验")
    void acceptsNotConditionAndValidAssigneeConfigs() {
        String xml = process(
                "<bpmn:startEvent id=\"start\"/>"
                + "<bpmn:userTask id=\"manager\" name=\"经理\"><bpmn:extensionElements>"
                + "<eaio:assignee type=\"USER\" config='{\"userIds\":[1,2]}'/>"
                + "</bpmn:extensionElements></bpmn:userTask>"
                + "<bpmn:exclusiveGateway id=\"gw\" default=\"f4\"/>"
                + "<bpmn:userTask id=\"finance\" name=\"财务\"><bpmn:extensionElements>"
                + "<eaio:assignee type=\"ORG_MANAGER\" config='{\"levelsUp\":2}'/>"
                + "</bpmn:extensionElements></bpmn:userTask>"
                + "<bpmn:endEvent id=\"end\"/>"
                + "<bpmn:sequenceFlow id=\"f1\" sourceRef=\"start\" targetRef=\"manager\"/>"
                + "<bpmn:sequenceFlow id=\"f2\" sourceRef=\"manager\" targetRef=\"gw\"/>"
                + conditionFlow("f3", "gw", "finance",
                        "{\"not\":{\"field\":\"amount\",\"op\":\"LT\",\"value\":0}}")
                + "<bpmn:sequenceFlow id=\"f4\" sourceRef=\"gw\" targetRef=\"end\"/>"
                + "<bpmn:sequenceFlow id=\"f5\" sourceRef=\"finance\" targetRef=\"end\"/>");

        ValidatedDefinition result = validator.validate(xml, SCHEMA);

        assertThat(result.nodes()).filteredOn(n -> "manager".equals(n.getNodeKey())).singleElement()
                .satisfies(n -> assertThat(n.getAssigneeType()).isEqualTo("USER"));
        assertThat(result.conditions()).hasSize(2);
    }

    @Test
    @DisplayName("非法审批人策略配置被拒绝")
    void rejectsInvalidAssigneeConfigs() {
        String userNoIds = process(
                "<bpmn:startEvent id=\"start\"/>"
                + "<bpmn:userTask id=\"approve\" name=\"审批\"><bpmn:extensionElements>"
                + "<eaio:assignee type=\"USER\" config='{\"userIds\":[]}'/>"
                + "</bpmn:extensionElements></bpmn:userTask>"
                + "<bpmn:endEvent id=\"end\"/>"
                + "<bpmn:sequenceFlow id=\"f1\" sourceRef=\"start\" targetRef=\"approve\"/>"
                + "<bpmn:sequenceFlow id=\"f2\" sourceRef=\"approve\" targetRef=\"end\"/>");
        assertThatThrownBy(() -> validator.validate(userNoIds, SCHEMA))
                .isInstanceOf(BusinessException.class)
                .hasMessageContaining("userIds");

        String orgBadLevel = process(
                "<bpmn:startEvent id=\"start\"/>"
                + "<bpmn:userTask id=\"approve\" name=\"审批\"><bpmn:extensionElements>"
                + "<eaio:assignee type=\"ORG_MANAGER\" config='{\"levelsUp\":0}'/>"
                + "</bpmn:extensionElements></bpmn:userTask>"
                + "<bpmn:endEvent id=\"end\"/>"
                + "<bpmn:sequenceFlow id=\"f1\" sourceRef=\"start\" targetRef=\"approve\"/>"
                + "<bpmn:sequenceFlow id=\"f2\" sourceRef=\"approve\" targetRef=\"end\"/>");
        assertThatThrownBy(() -> validator.validate(orgBadLevel, SCHEMA))
                .isInstanceOf(BusinessException.class)
                .hasMessageContaining("levelsUp");

        String roleMissing = process(
                "<bpmn:startEvent id=\"start\"/>"
                + "<bpmn:userTask id=\"approve\" name=\"审批\"><bpmn:extensionElements>"
                + "<eaio:assignee type=\"ROLE\" config='{\"orgScope\":\"ORG\"}'/>"
                + "</bpmn:extensionElements></bpmn:userTask>"
                + "<bpmn:endEvent id=\"end\"/>"
                + "<bpmn:sequenceFlow id=\"f1\" sourceRef=\"start\" targetRef=\"approve\"/>"
                + "<bpmn:sequenceFlow id=\"f2\" sourceRef=\"approve\" targetRef=\"end\"/>");
        assertThatThrownBy(() -> validator.validate(roleMissing, SCHEMA))
                .isInstanceOf(BusinessException.class)
                .hasMessageContaining("roleCode");

        String positionMissing = process(
                "<bpmn:startEvent id=\"start\"/>"
                + "<bpmn:userTask id=\"approve\" name=\"审批\"><bpmn:extensionElements>"
                + "<eaio:assignee type=\"POSITION_LEVEL\" config='{\"orgScope\":\"ORG_SUBTREE\"}'/>"
                + "</bpmn:extensionElements></bpmn:userTask>"
                + "<bpmn:endEvent id=\"end\"/>"
                + "<bpmn:sequenceFlow id=\"f1\" sourceRef=\"start\" targetRef=\"approve\"/>"
                + "<bpmn:sequenceFlow id=\"f2\" sourceRef=\"approve\" targetRef=\"end\"/>");
        assertThatThrownBy(() -> validator.validate(positionMissing, SCHEMA))
                .isInstanceOf(BusinessException.class)
                .hasMessageContaining("minLevel");
    }

    @Test
    @DisplayName("条件嵌套超过 3 层被拒绝")
    void rejectsTooDeepConditionTree() {
        String xml = process(
                "<bpmn:startEvent id=\"start\"/>"
                + "<bpmn:exclusiveGateway id=\"gw\" default=\"f3\"/>"
                + "<bpmn:endEvent id=\"end\"/>"
                + "<bpmn:sequenceFlow id=\"f1\" sourceRef=\"start\" targetRef=\"gw\"/>"
                + conditionFlow("f2", "gw", "end",
                        "{\"all\":[{\"all\":[{\"all\":[{\"all\":[{\"field\":\"amount\",\"op\":\"GT\",\"value\":1}]}]}]}]}")
                + "<bpmn:sequenceFlow id=\"f3\" sourceRef=\"gw\" targetRef=\"end\"/>");

        assertThatThrownBy(() -> validator.validate(xml, SCHEMA))
                .isInstanceOf(BusinessException.class)
                .hasMessageContaining("嵌套深度");
    }

    @Test
    @DisplayName("节点超时 REMIND 与 ESCALATE 配置随定义版本保存")
    void savesTimeoutConfig() {
        ValidatedDefinition remind = validator.validate(
                timeoutProcess("<eaio:timeout seconds=\"3600\" action=\"REMIND\" remindIntervalSeconds=\"600\"/>"),
                SCHEMA);
        assertThat(remind.nodes()).filteredOn(n -> "approve".equals(n.getNodeKey())).singleElement()
                .satisfies(n -> {
                    assertThat(n.getTimeoutSeconds()).isEqualTo(3600);
                    assertThat(n.getTimeoutAction()).isEqualTo("REMIND");
                    assertThat(n.getRemindIntervalSeconds()).isEqualTo(600);
                });

        ValidatedDefinition escalate = validator.validate(
                timeoutProcess("<eaio:timeout seconds=\"600\" action=\"ESCALATE\"/>"), SCHEMA);
        assertThat(escalate.nodes()).filteredOn(n -> "approve".equals(n.getNodeKey())).singleElement()
                .satisfies(n -> {
                    assertThat(n.getTimeoutSeconds()).isEqualTo(600);
                    assertThat(n.getTimeoutAction()).isEqualTo("ESCALATE");
                    assertThat(n.getRemindIntervalSeconds()).isNull();
                });
    }

    @Test
    @DisplayName("节点超时配置非法时拒绝")
    void rejectsInvalidTimeoutConfig() {
        assertThatThrownBy(() -> validator.validate(
                timeoutProcess("<eaio:timeout seconds=\"59\" action=\"REMIND\" remindIntervalSeconds=\"600\"/>"),
                SCHEMA))
                .isInstanceOf(BusinessException.class)
                .hasMessageContaining("不能小于 60");

        assertThatThrownBy(() -> validator.validate(
                timeoutProcess("<eaio:timeout seconds=\"600\" action=\"TRANSFER\"/>"), SCHEMA))
                .isInstanceOf(BusinessException.class)
                .hasMessageContaining("action 非法");

        assertThatThrownBy(() -> validator.validate(
                timeoutProcess("<eaio:timeout seconds=\"600\" action=\"REMIND\"/>"), SCHEMA))
                .isInstanceOf(BusinessException.class)
                .hasMessageContaining("REMIND 必须配置");

        assertThatThrownBy(() -> validator.validate(
                timeoutProcess("<eaio:timeout seconds=\"600\" action=\"REMIND\" remindIntervalSeconds=\"59\"/>"),
                SCHEMA))
                .isInstanceOf(BusinessException.class)
                .hasMessageContaining("remindIntervalSeconds 不能小于 60");
    }

    @Test
    @DisplayName("DOCTYPE 与外部实体声明被拒绝")
    void rejectsDoctypeAndExternalEntities() {
        String doctype = "<!DOCTYPE definitions [<!ENTITY xxe SYSTEM \"file:///etc/passwd\">]>";
        String xxe = "<bpmn:definitions " + NS + ">" + doctype
                + "<bpmn:process id=\"expense\" isExecutable=\"true\">"
                + "<bpmn:startEvent id=\"start\"/><bpmn:endEvent id=\"end\"/>"
                + "<bpmn:sequenceFlow id=\"f1\" sourceRef=\"start\" targetRef=\"end\"/>"
                + "</bpmn:process></bpmn:definitions>";
        assertThatThrownBy(() -> validator.validate(xxe, SCHEMA))
                .isInstanceOf(BusinessException.class)
                .hasMessageContaining("BPMN XML 解析失败")
                .extracting(e -> ((BusinessException) e).getCode()).isEqualTo(23003);
        String entityRef = validXml().replace("经理审批", "&xxe;");
        assertThatThrownBy(() -> validator.validate(entityRef, SCHEMA))
                .isInstanceOf(BusinessException.class)
                .hasMessageContaining("BPMN XML 解析失败");
    }

    @Test
    @DisplayName("BPMN XML 超过 512KB 被拒绝")
    void rejectsXmlOver512Kb() {
        String padding = " ".repeat(BpmnValidator.MAX_XML_BYTES);
        String xml = "<bpmn:definitions " + NS + ">" + padding
                + "<bpmn:process id=\"expense\" isExecutable=\"true\"/>"
                + "</bpmn:definitions>";
        assertThatThrownBy(() -> validator.validate(xml, SCHEMA))
                .isInstanceOf(BusinessException.class)
                .hasMessageContaining("512KB");
    }

    @Test
    @DisplayName("条件值中的表达式片段不进入生成的条件表达式")
    void conditionValuesNeverEnterGeneratedExpression() {
        String payload = "${T(java.lang.Runtime).getRuntime().exec('calc')}; ' OR '1'='1";
        String escaped = payload.replace("&", "&amp;").replace("<", "&lt;").replace(">", "&gt;");
        String xml = process(
                "<bpmn:startEvent id=\"start\"/>"
                + "<bpmn:exclusiveGateway id=\"gw\" default=\"f3\"/>"
                + userTask("finance", "财务审批")
                + "<bpmn:endEvent id=\"end\"/>"
                + "<bpmn:sequenceFlow id=\"f1\" sourceRef=\"start\" targetRef=\"gw\"/>"
                + conditionFlow("f2", "gw", "finance",
                        "{\"field\":\"reason\",\"op\":\"EQ\",\"value\":\"" + escaped + "\"}")
                + "<bpmn:sequenceFlow id=\"f3\" sourceRef=\"gw\" targetRef=\"end\"/>"
                + "<bpmn:sequenceFlow id=\"f4\" sourceRef=\"finance\" targetRef=\"end\"/>");

        ValidatedDefinition result = validator.validate(xml, SCHEMA);

        assertThat(result.conditions()).filteredOn(c -> "finance".equals(c.getTargetNodeKey()))
                .singleElement()
                .satisfies(c -> {
                    assertThat(c.getConditionJson()).contains("Runtime").contains("OR");
                    assertThat(c.getExprText()).isEqualTo("__cond_gw == 'finance'");
                });
        assertThat(result.deployXml()).contains("__cond_gw == 'finance'")
                .doesNotContain("Runtime")
                .doesNotContain("exec")
                .doesNotContain("1'='1");
    }
}
