package com.eaio.workflow.application.definition;

import static org.assertj.core.api.Assertions.assertThat;

import java.util.List;

import com.eaio.workflow.application.definition.DefinitionDiffCalculator.DiffResult;
import com.eaio.workflow.domain.definition.ProcessCondition;
import com.eaio.workflow.domain.definition.ProcessFormBinding;
import com.eaio.workflow.domain.definition.ProcessNode;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;

class DefinitionDiffCalculatorTest {

    private static ProcessNode node(String key, String name, String type) {
        ProcessNode node = new ProcessNode();
        node.setNodeKey(key);
        node.setNodeName(name);
        node.setNodeType(type);
        return node;
    }

    private static ProcessCondition condition(String source, String target, String json, boolean isDefault) {
        ProcessCondition condition = new ProcessCondition();
        condition.setSourceNodeKey(source);
        condition.setTargetNodeKey(target);
        condition.setConditionJson(json);
        condition.setIsDefault(isDefault);
        return condition;
    }

    private static ProcessFormBinding binding(String nodeKey, Long templateId) {
        ProcessFormBinding binding = new ProcessFormBinding();
        binding.setNodeKey(nodeKey);
        binding.setFormTemplateId(templateId);
        return binding;
    }

    @Test
    @DisplayName("能识别节点增删改、条件变更与表单绑定变更")
    void diffsProjections() {
        List<ProcessNode> fromNodes = List.of(node("start", "开始", "START"), node("a", "审批A", "USER_TASK"),
                node("old", "旧节点", "USER_TASK"));
        List<ProcessNode> toNodes = List.of(node("start", "开始", "START"), node("a", "审批A改名", "USER_TASK"),
                node("new", "新节点", "USER_TASK"));
        List<ProcessCondition> fromConditions = List.of(condition("gw", "a", "{\"field\":\"amount\"}", false));
        List<ProcessCondition> toConditions = List.of(condition("gw", "a", "{\"field\":\"days\"}", false),
                condition("gw", "new", "{\"default\":true}", true));
        List<ProcessFormBinding> fromBindings = List.of(binding("a", 1L));
        List<ProcessFormBinding> toBindings = List.of(binding("a", 2L), binding("new", 3L));

        DiffResult diff = DefinitionDiffCalculator.diff(fromNodes, toNodes, fromConditions, toConditions,
                fromBindings, toBindings);

        assertThat(diff.addedNodes()).containsExactly("new");
        assertThat(diff.removedNodes()).containsExactly("old");
        assertThat(diff.changedNodes()).containsExactly("a");
        assertThat(diff.changedBindings()).containsExactlyInAnyOrder("a", "new");
    }

    @Test
    @DisplayName("相同定义 diff 为空")
    void identicalProjectionsHaveEmptyDiff() {
        List<ProcessNode> nodes = List.of(node("start", "开始", "START"), node("end", "结束", "END"));
        List<ProcessFormBinding> bindings = List.of(binding("start", 1L));

        DiffResult diff = DefinitionDiffCalculator.diff(nodes, nodes, List.of(), List.of(),
                bindings, bindings);

        assertThat(diff.addedNodes()).isEmpty();
        assertThat(diff.removedNodes()).isEmpty();
        assertThat(diff.changedNodes()).isEmpty();
        assertThat(diff.changedBindings()).isEmpty();
    }
}
