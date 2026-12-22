package com.eaio.workflow.application.instance;

import java.io.StringReader;
import java.util.ArrayDeque;
import java.util.ArrayList;
import java.util.Deque;
import java.util.HashMap;
import java.util.HashSet;
import java.util.LinkedHashMap;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;

import javax.xml.XMLConstants;
import javax.xml.parsers.DocumentBuilder;
import javax.xml.parsers.DocumentBuilderFactory;

import com.eaio.common.exception.BusinessException;
import com.eaio.workflow.api.WorkflowErrorCode;
import com.eaio.workflow.application.definition.BpmnValidator;
import com.eaio.workflow.application.definition.ConditionEvaluator;
import com.eaio.workflow.domain.definition.ProcessDefinition;
import org.w3c.dom.Document;
import org.w3c.dom.Element;
import org.w3c.dom.NodeList;
import org.xml.sax.InputSource;

public final class GatewayRouter {

    private static final String BPMN_NS = BpmnValidator.BPMN_NS;
    private static final String EAIO_NS = BpmnValidator.EAIO_NS;
    private static final Map<String, String> NODE_TYPES = Map.of(
            "startEvent", "START",
            "userTask", "USER_TASK",
            "exclusiveGateway", "EXCLUSIVE_GATEWAY",
            "parallelGateway", "PARALLEL_GATEWAY",
            "subProcess", "SUB_PROCESS",
            "endEvent", "END");

    public record Decision(String gatewayKey, String targetNodeKey, boolean defaultBranch) {
    }

    public record RouteResult(Map<String, Object> variables, List<Decision> decisions) {
    }

    private record Edge(String id, String target, String conditionJson) {
    }

    private record FlowNode(String key, String type, String parentKey) {
    }

    private static final class Graph {
        final Map<String, FlowNode> nodes = new LinkedHashMap<>();
        final Map<String, List<Edge>> outgoing = new LinkedHashMap<>();
        final Map<String, String> defaultEdges = new HashMap<>();
        String startKey;
    }

    private GatewayRouter() {
    }

    public static RouteResult routeFromStart(ProcessDefinition definition, Map<String, Object> variables) {
        Graph graph = parse(definition);
        if (graph.startKey == null) {
            throw routeError("流程定义缺少 startEvent");
        }
        return traverse(graph, graph.startKey, true, variables);
    }

    public static RouteResult routeAfter(ProcessDefinition definition, String fromNodeKey,
            Map<String, Object> variables) {
        Graph graph = parse(definition);
        if (fromNodeKey == null || !graph.nodes.containsKey(fromNodeKey)) {
            throw routeError("路由起点节点不存在: " + fromNodeKey);
        }
        return traverse(graph, fromNodeKey, false, variables);
    }

    private static RouteResult traverse(Graph graph, String fromKey, boolean includeFromNode,
            Map<String, Object> inputVariables) {
        Map<String, Object> variables = new LinkedHashMap<>();
        if (inputVariables != null) {
            variables.putAll(inputVariables);
        }
        List<Decision> decisions = new ArrayList<>();
        Set<String> visited = new LinkedHashSet<>();
        Deque<String> queue = new ArrayDeque<>();
        if (includeFromNode) {
            queue.add(fromKey);
        } else {
            visited.add(fromKey);
            graph.outgoing.getOrDefault(fromKey, List.of()).forEach(edge -> queue.add(edge.target));
        }
        while (!queue.isEmpty()) {
            String key = queue.poll();
            if (!visited.add(key)) {
                continue;
            }
            FlowNode node = graph.nodes.get(key);
            if (node == null) {
                throw routeError("路由节点不存在: " + key);
            }
            switch (node.type()) {
                case "START", "PARALLEL_GATEWAY" -> enqueueTargets(graph, key, queue);
                case "EXCLUSIVE_GATEWAY" -> {
                    ChosenEdge chosen = chooseEdge(graph, node, variables);
                    variables.put("__cond_" + key, chosen.target());
                    decisions.add(new Decision(key, chosen.target(), chosen.defaultBranch()));
                    queue.add(chosen.target());
                }
                case "SUB_PROCESS" -> {
                    enqueueSubProcessEntries(graph, key, queue);
                    enqueueTargets(graph, key, queue);
                }
                default -> {
                }
            }
        }
        return new RouteResult(variables, decisions);
    }

    private record ChosenEdge(String target, boolean defaultBranch) {
    }

    private static ChosenEdge chooseEdge(Graph graph, FlowNode node, Map<String, Object> variables) {
        String key = node.key();
        List<Edge> edges = graph.outgoing.getOrDefault(key, List.of());
        if (edges.isEmpty()) {
            throw routeError("排他网关缺少出边: " + key);
        }
        String defaultId = graph.defaultEdges.get(key);
        for (Edge edge : edges) {
            if (edge.id().equals(defaultId)) {
                continue;
            }
            if (edge.conditionJson() == null || edge.conditionJson().isBlank()) {
                throw routeError("排他网关出边缺少条件: " + edge.id());
            }
            if (ConditionEvaluator.evaluate(edge.conditionJson(), variables)) {
                return new ChosenEdge(edge.target(), false);
            }
        }
        if (defaultId != null) {
            for (Edge edge : edges) {
                if (edge.id().equals(defaultId)) {
                    return new ChosenEdge(edge.target(), true);
                }
            }
        }
        throw routeError("排他网关无匹配分支且未配置默认分支: " + key);
    }

    private static void enqueueTargets(Graph graph, String key, Deque<String> queue) {
        graph.outgoing.getOrDefault(key, List.of()).forEach(edge -> queue.add(edge.target()));
    }

    private static void enqueueSubProcessEntries(Graph graph, String subProcessKey, Deque<String> queue) {
        Set<String> hasIncomingInScope = new HashSet<>();
        for (Map.Entry<String, List<Edge>> entry : graph.outgoing.entrySet()) {
            FlowNode source = graph.nodes.get(entry.getKey());
            if (source == null || !subProcessKey.equals(source.parentKey())) {
                continue;
            }
            for (Edge edge : entry.getValue()) {
                hasIncomingInScope.add(edge.target());
            }
        }
        for (FlowNode inner : graph.nodes.values()) {
            if (subProcessKey.equals(inner.parentKey()) && !hasIncomingInScope.contains(inner.key())) {
                queue.add(inner.key());
            }
        }
    }

    private static Graph parse(ProcessDefinition definition) {
        if (definition == null || definition.getBpmnXml() == null || definition.getBpmnXml().isBlank()) {
            throw routeError("流程定义缺少 BPMN XML");
        }
        Document document;
        try {
            DocumentBuilderFactory factory = DocumentBuilderFactory.newInstance();
            factory.setNamespaceAware(true);
            factory.setFeature("http://apache.org/xml/features/disallow-doctype-decl", true);
            factory.setFeature("http://xml.org/sax/features/external-general-entities", false);
            factory.setFeature("http://xml.org/sax/features/external-parameter-entities", false);
            factory.setFeature("http://apache.org/xml/features/nonvalidating/load-external-dtd", false);
            factory.setXIncludeAware(false);
            factory.setExpandEntityReferences(false);
            factory.setAttribute(XMLConstants.ACCESS_EXTERNAL_DTD, "");
            factory.setAttribute(XMLConstants.ACCESS_EXTERNAL_SCHEMA, "");
            DocumentBuilder builder = factory.newDocumentBuilder();
            document = builder.parse(new InputSource(new StringReader(definition.getBpmnXml())));
        } catch (Exception e) {
            throw routeError("流程路由解析失败: " + e.getMessage());
        }
        Element process = null;
        for (Element child : childElements(document.getDocumentElement())) {
            if (BPMN_NS.equals(child.getNamespaceURI()) && "process".equals(child.getLocalName())) {
                process = child;
                break;
            }
        }
        if (process == null) {
            throw routeError("BPMN 缺少 process 元素");
        }
        Graph graph = new Graph();
        collect(process, null, graph);
        return graph;
    }

    private static void collect(Element container, String parentKey, Graph graph) {
        for (Element child : childElements(container)) {
            if (!BPMN_NS.equals(child.getNamespaceURI())) {
                continue;
            }
            String local = child.getLocalName();
            if ("sequenceFlow".equals(local)) {
                String id = child.getAttribute("id");
                String source = child.getAttribute("sourceRef");
                String target = child.getAttribute("targetRef");
                if (id.isBlank() || source.isBlank() || target.isBlank()) {
                    throw routeError("sequenceFlow 缺少 id/sourceRef/targetRef");
                }
                graph.outgoing.computeIfAbsent(source, k -> new ArrayList<>())
                        .add(new Edge(id, target, conditionOf(child)));
                continue;
            }
            String type = NODE_TYPES.get(local);
            if (type == null) {
                continue;
            }
            String id = child.getAttribute("id");
            if (id.isBlank()) {
                throw routeError("流程节点缺少 id: " + local);
            }
            graph.nodes.put(id, new FlowNode(id, type, parentKey));
            if ("START".equals(type)) {
                graph.startKey = id;
            }
            if ("EXCLUSIVE_GATEWAY".equals(type)) {
                String defaultId = child.getAttribute("default");
                if (!defaultId.isBlank()) {
                    graph.defaultEdges.put(id, defaultId);
                }
            }
            if ("SUB_PROCESS".equals(type)) {
                collect(child, id, graph);
            }
        }
    }

    private static String conditionOf(Element flow) {
        for (Element ext : childElements(flow)) {
            if (!BPMN_NS.equals(ext.getNamespaceURI()) || !"extensionElements".equals(ext.getLocalName())) {
                continue;
            }
            for (Element item : childElements(ext)) {
                if (EAIO_NS.equals(item.getNamespaceURI()) && "condition".equals(item.getLocalName())) {
                    String text = item.getTextContent();
                    return text == null ? null : text.trim();
                }
            }
        }
        return null;
    }

    private static List<Element> childElements(Element parent) {
        List<Element> result = new ArrayList<>();
        if (parent == null) {
            return result;
        }
        NodeList children = parent.getChildNodes();
        for (int i = 0; i < children.getLength(); i++) {
            if (children.item(i) instanceof Element element) {
                result.add(element);
            }
        }
        return result;
    }

    private static BusinessException routeError(String message) {
        return new BusinessException(WorkflowErrorCode.WF_CONDITION_INVALID, message);
    }
}
