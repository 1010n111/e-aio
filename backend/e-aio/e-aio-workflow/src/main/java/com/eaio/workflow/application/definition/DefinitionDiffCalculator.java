package com.eaio.workflow.application.definition;

import java.util.ArrayList;
import java.util.HashMap;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Objects;
import java.util.Set;
import java.util.TreeMap;
import java.util.TreeSet;

import com.eaio.common.exception.JsonException;
import com.eaio.common.json.JsonUtils;
import com.eaio.workflow.domain.definition.ProcessCondition;
import com.eaio.workflow.domain.definition.ProcessFormBinding;
import com.eaio.workflow.domain.definition.ProcessNode;

/**
 * 流程定义版本最小差异（P1-6 册 3.2/5.2）：节点增删改、节点出边条件变化与表单绑定变化。
 */
public final class DefinitionDiffCalculator {

    private DefinitionDiffCalculator() {
    }

    public record DiffResult(
            List<String> addedNodes,
            List<String> removedNodes,
            List<String> changedNodes,
            List<String> changedBindings) {
    }

    public static DiffResult diff(List<ProcessNode> fromNodes, List<ProcessNode> toNodes,
            List<ProcessCondition> fromConditions, List<ProcessCondition> toConditions,
            List<ProcessFormBinding> fromBindings, List<ProcessFormBinding> toBindings) {
        Map<String, ProcessNode> fromNodeMap = indexNodes(fromNodes);
        Map<String, ProcessNode> toNodeMap = indexNodes(toNodes);
        Map<String, List<String>> fromConditionSignatures = conditionSignatures(fromConditions);
        Map<String, List<String>> toConditionSignatures = conditionSignatures(toConditions);

        Set<String> added = new TreeSet<>();
        Set<String> removed = new TreeSet<>();
        for (String key : fromNodeMap.keySet()) {
            if (!toNodeMap.containsKey(key)) {
                removed.add(key);
            }
        }
        for (String key : toNodeMap.keySet()) {
            if (!fromNodeMap.containsKey(key)) {
                added.add(key);
            }
        }

        Set<String> changed = new TreeSet<>();
        for (String key : fromNodeMap.keySet()) {
            ProcessNode to = toNodeMap.get(key);
            if (to == null) {
                continue;
            }
            ProcessNode from = fromNodeMap.get(key);
            boolean nodeChanged = !Objects.equals(from.getNodeName(), to.getNodeName())
                    || !Objects.equals(from.getNodeType(), to.getNodeType())
                    || !Objects.equals(from.getParentNodeKey(), to.getParentNodeKey())
                    || !Objects.equals(from.getAssigneeType(), to.getAssigneeType())
                    || !Objects.equals(normalizeJson(from.getAssigneeConfig()), normalizeJson(to.getAssigneeConfig()))
                    || !Objects.equals(normalizeMode(from.getMultiInstanceMode()), normalizeMode(to.getMultiInstanceMode()))
                    || !Objects.equals(from.getTimeoutSeconds(), to.getTimeoutSeconds())
                    || !Objects.equals(from.getTimeoutAction(), to.getTimeoutAction())
                    || !Objects.equals(from.getRemindIntervalSeconds(), to.getRemindIntervalSeconds())
                    || !Objects.equals(from.getSodPermissionCode(), to.getSodPermissionCode());
            boolean conditionsChanged = !Objects.equals(
                    fromConditionSignatures.getOrDefault(key, List.of()),
                    toConditionSignatures.getOrDefault(key, List.of()));
            if (nodeChanged || conditionsChanged) {
                changed.add(key);
            }
        }

        Map<String, Long> fromBindingMap = indexBindings(fromBindings);
        Map<String, Long> toBindingMap = indexBindings(toBindings);
        Set<String> bindingKeys = new TreeSet<>();
        bindingKeys.addAll(fromBindingMap.keySet());
        bindingKeys.addAll(toBindingMap.keySet());
        Set<String> changedBindings = new TreeSet<>();
        for (String key : bindingKeys) {
            if (!Objects.equals(fromBindingMap.get(key), toBindingMap.get(key))) {
                changedBindings.add(key);
            }
        }
        return new DiffResult(new ArrayList<>(added), new ArrayList<>(removed),
                new ArrayList<>(changed), new ArrayList<>(changedBindings));
    }

    private static Map<String, ProcessNode> indexNodes(List<ProcessNode> nodes) {
        Map<String, ProcessNode> result = new LinkedHashMap<>();
        for (ProcessNode node : nodes == null ? List.<ProcessNode>of() : nodes) {
            result.put(node.getNodeKey(), node);
        }
        return result;
    }

    private static Map<String, List<String>> conditionSignatures(List<ProcessCondition> conditions) {
        Map<String, List<String>> result = new HashMap<>();
        for (ProcessCondition condition : conditions == null ? List.<ProcessCondition>of() : conditions) {
            String signature = condition.getTargetNodeKey() + "|"
                    + normalizeJson(condition.getConditionJson()) + "|"
                    + Boolean.TRUE.equals(condition.getIsDefault());
            result.computeIfAbsent(condition.getSourceNodeKey(), k -> new ArrayList<>()).add(signature);
        }
        for (Map.Entry<String, List<String>> entry : result.entrySet()) {
            entry.getValue().sort(String::compareTo);
        }
        return result;
    }

    private static String normalizeMode(String mode) {
        return mode == null || mode.isBlank() ? "NONE" : mode;
    }

    private static Map<String, Long> indexBindings(List<ProcessFormBinding> bindings) {
        Map<String, Long> result = new TreeMap<>();
        for (ProcessFormBinding binding : bindings == null ? List.<ProcessFormBinding>of() : bindings) {
            result.put(binding.getNodeKey(), binding.getFormTemplateId());
        }
        return result;
    }

    private static String normalizeJson(String json) {
        if (json == null || json.isBlank()) {
            return null;
        }
        try {
            Map<String, Object> map = JsonUtils.toMap(json);
            return map == null ? null : JsonUtils.toJson(map);
        } catch (JsonException e) {
            return json.trim();
        }
    }
}
