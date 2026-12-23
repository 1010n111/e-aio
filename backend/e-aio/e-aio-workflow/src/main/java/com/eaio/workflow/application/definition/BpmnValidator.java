package com.eaio.workflow.application.definition;

import java.io.IOException;
import java.io.StringReader;
import java.io.StringWriter;
import java.nio.charset.StandardCharsets;
import java.util.ArrayDeque;
import java.util.ArrayList;
import java.util.Collection;
import java.util.Comparator;
import java.util.Deque;
import java.util.HashMap;
import java.util.HashSet;
import java.util.LinkedHashMap;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Map;
import java.util.Objects;
import java.util.Set;
import java.util.regex.Pattern;

import javax.xml.XMLConstants;
import javax.xml.parsers.DocumentBuilder;
import javax.xml.parsers.DocumentBuilderFactory;
import javax.xml.parsers.ParserConfigurationException;
import javax.xml.transform.OutputKeys;
import javax.xml.transform.Transformer;
import javax.xml.transform.TransformerException;
import javax.xml.transform.TransformerFactory;
import javax.xml.transform.dom.DOMSource;
import javax.xml.transform.stream.StreamResult;

import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.stereotype.Component;
import org.w3c.dom.Attr;
import org.w3c.dom.Document;
import org.w3c.dom.Element;
import org.w3c.dom.NamedNodeMap;
import org.w3c.dom.NodeList;
import org.xml.sax.ErrorHandler;
import org.xml.sax.InputSource;
import org.xml.sax.SAXException;
import org.xml.sax.SAXParseException;

import com.eaio.common.exception.BusinessException;
import com.eaio.common.exception.JsonException;
import com.eaio.common.exception.SystemException;
import com.eaio.common.json.JsonUtils;
import com.eaio.workflow.api.WorkflowErrorCode;
import com.eaio.workflow.domain.definition.ProcessCondition;
import com.eaio.workflow.domain.definition.ProcessNode;

@Component
public class BpmnValidator {

    public static final String BPMN_NS = "http://www.omg.org/spec/BPMN/20100524/MODEL";
    public static final String EAIO_NS = "http://eaio.io/schema/workflow";
    public static final String XSI_NS = "http://www.w3.org/2001/XMLSchema-instance";
    public static final int MAX_XML_BYTES = 512 * 1024;

    private static final Pattern ID_PATTERN = Pattern.compile("[A-Za-z0-9_]+");
    private static final Logger log = LoggerFactory.getLogger(BpmnValidator.class);
    private static final Set<String> TOP_FLOW_ELEMENTS = Set.of(
            "userTask", "exclusiveGateway", "parallelGateway", "subProcess", "endEvent");
    private static final Set<String> INNER_FLOW_ELEMENTS = Set.of(
            "userTask", "exclusiveGateway", "parallelGateway", "endEvent");
    private static final Set<String> ASSIGNEE_TYPES = Set.of(
            "INITIATOR", "ORG_MANAGER", "USER", "ROLE", "POSITION_LEVEL");
    private static final Set<String> MULTI_INSTANCE_MODES = Set.of("NONE", "ALL", "ANY");
    private static final Set<String> TIMEOUT_ACTIONS = Set.of("REMIND", "ESCALATE");
    private static final Set<String> SCALAR_TYPES = Set.of("string", "number", "integer", "boolean");
    private static final Set<String> OPS = Set.of(
            "EQ", "NE", "GT", "GE", "LT", "LE", "IN", "NOT_IN", "CONTAINS", "IS_NULL", "NOT_NULL", "BETWEEN");
    private static final Set<String> IGNORED_CHILDREN = Set.of("incoming", "outgoing", "documentation");

    public record ValidatedDefinition(
            List<ProcessNode> nodes,
            List<ProcessCondition> conditions,
            Map<String, String> formTemplateKeys,
            String deployXml) {
    }

    private static final class FlowInfo {
        String id;
        String source;
        String target;
        String parentKey;
        String conditionJson;
        boolean isDefault;
    }

    private static final class ParseContext {
        final Element documentElement;
        final Element process;
        final Map<String, ProcessNode> nodes = new LinkedHashMap<>();
        final List<Element> nodeElements = new ArrayList<>();
        final List<FlowInfo> flows = new ArrayList<>();
        final Map<String, String> formTemplateKeys = new LinkedHashMap<>();
        final Set<String> allIds = new HashSet<>();
        final Map<String, Object> variableSchema;
        int sortOrder;

        ParseContext(Element documentElement, Element process, Map<String, Object> variableSchema) {
            this.documentElement = documentElement;
            this.process = process;
            this.variableSchema = variableSchema;
        }
    }

    public ValidatedDefinition validate(String bpmnXml, Map<String, Object> variableSchema) {
        if (bpmnXml == null || bpmnXml.isBlank()) {
            throw validation("BPMN XML 不能为空");
        }
        if (bpmnXml.getBytes(StandardCharsets.UTF_8).length > MAX_XML_BYTES) {
            throw validation("BPMN XML 超过 512KB 上限");
        }
        Map<String, Object> schema = variableSchema == null ? Map.of() : variableSchema;
        Map<String, SchemaProperty> properties = validateVariableSchema(schema);

        Document document;
        try {
            DocumentBuilder builder = secureDocumentBuilderFactory().newDocumentBuilder();
            builder.setErrorHandler(new ThrowingErrorHandler());
            document = builder.parse(new InputSource(new StringReader(bpmnXml)));
        } catch (ParserConfigurationException | SAXException | IOException e) {
            throw validation("BPMN XML 解析失败: " + rootMessage(e));
        }

        Element root = document.getDocumentElement();
        if (root == null || !BPMN_NS.equals(root.getNamespaceURI()) || !"definitions".equals(root.getLocalName())) {
            throw validation("根元素必须是 BPMN definitions");
        }

        List<Element> processes = bpmnChildren(root, Set.of("process"), Set.of());
        if (processes.size() != 1) {
            throw validation("必须且只能包含一个 BPMN process");
        }
        Element process = processes.get(0);
        String processId = requiredId(process, "process");
        String executable = process.getAttribute("isExecutable");
        if (!executable.isBlank() && !"true".equals(executable)) {
            throw validation("process 必须可执行（isExecutable=true）");
        }

        ParseContext ctx = new ParseContext(root, process, schema);
        ctx.allIds.add(processId);
        parseProcessChildren(ctx, process, null, false);
        validateGraph(ctx, properties);
        List<ProcessCondition> conditions = buildConditions(ctx, properties);
        String deployXml = buildDeployXml(document, ctx);
        return new ValidatedDefinition(new ArrayList<>(ctx.nodes.values()), conditions,
                Map.copyOf(ctx.formTemplateKeys), deployXml);
    }

    private void parseProcessChildren(ParseContext ctx, Element container, String parentKey, boolean inner) {
        NodeList children = container.getChildNodes();
        for (int i = 0; i < children.getLength(); i++) {
            if (!(children.item(i) instanceof Element element)) {
                continue;
            }
            if (!BPMN_NS.equals(element.getNamespaceURI())) {
                throw validation("不支持的命名空间元素: " + element.getNodeName());
            }
            String local = element.getLocalName();
            if (IGNORED_CHILDREN.contains(local)) {
                continue;
            }
            if ("sequenceFlow".equals(local)) {
                parseFlow(ctx, element, parentKey);
                continue;
            }
            if ("startEvent".equals(local)) {
                if (inner) {
                    throw validation("子流程内不支持 startEvent");
                }
                parseStartEvent(ctx, element);
                continue;
            }
            Set<String> allowed = inner ? INNER_FLOW_ELEMENTS : TOP_FLOW_ELEMENTS;
            if (!allowed.contains(local)) {
                throw validation("不支持的 BPMN 元素: " + local);
            }
            switch (local) {
                case "userTask" -> parseUserTask(ctx, element, parentKey);
                case "exclusiveGateway" -> parseGateway(ctx, element, "EXCLUSIVE_GATEWAY", parentKey);
                case "parallelGateway" -> parseGateway(ctx, element, "PARALLEL_GATEWAY", parentKey);
                case "subProcess" -> parseSubProcess(ctx, element, parentKey);
                case "endEvent" -> parseEndEvent(ctx, element, parentKey);
                default -> throw validation("不支持的 BPMN 元素: " + local);
            }
        }
    }

    private void parseStartEvent(ParseContext ctx, Element element) {
        String id = registerElement(ctx, element, "startEvent");
        ProcessNode node = newNode(ctx, id, element, "START", null);
        List<Element> extensions = extensionElements(element, true);
        Map<String, Element> parsed = parseExtensions(ctx, extensions, Set.of("form"), id);
        applyForm(ctx, parsed.get("form"), node);
        ctx.nodes.put(id, node);
        ctx.nodeElements.add(element);
    }

    private void parseUserTask(ParseContext ctx, Element element, String parentKey) {
        String id = registerElement(ctx, element, "userTask");
        ProcessNode node = newNode(ctx, id, element, "USER_TASK", parentKey);
        List<Element> extensions = extensionElements(element, true);
        Map<String, Element> parsed = parseExtensions(ctx, extensions,
                Set.of("assignee", "multiInstance", "form", "timeout", "sod"), id);

        Element assignee = parsed.get("assignee");
        if (assignee == null) {
            throw validation("userTask 缺少 eaio:assignee: " + id);
        }
        String assigneeType = attr(assignee, "type");
        if (assigneeType == null || !ASSIGNEE_TYPES.contains(assigneeType)) {
            throw validation("userTask 办理人类型非法: " + id);
        }
        String assigneeConfig = null;
        Map<String, Object> assigneeConfigMap = Map.of();
        String configRaw = attr(assignee, "config");
        if (configRaw != null && !configRaw.isBlank()) {
            try {
                Map<String, Object> config = JsonUtils.toMap(configRaw);
                if (config == null) {
                    throw validation("eaio:assignee config 必须是 JSON 对象: " + id);
                }
                assigneeConfigMap = config;
                assigneeConfig = JsonUtils.toJson(config);
            } catch (JsonException e) {
                throw validation("eaio:assignee config 必须是 JSON 对象: " + id);
            }
        }
        validateAssigneeConfig(assigneeType, assigneeConfigMap, id);
        node.setAssigneeType(assigneeType);
        node.setAssigneeConfig(assigneeConfig);

        Element multi = parsed.get("multiInstance");
        if (multi != null) {
            String mode = attr(multi, "mode");
            if (mode != null && !mode.isBlank() && !MULTI_INSTANCE_MODES.contains(mode)) {
                throw validation("eaio:multiInstance mode 非法: " + id);
            }
            node.setMultiInstanceMode(mode == null || mode.isBlank() ? "NONE" : mode);
        }

        Element timeout = parsed.get("timeout");
        if (timeout != null) {
            Integer seconds = requiredInt(timeout, "seconds", id, "timeout");
            if (seconds < 60) {
                throw validation("eaio:timeout seconds 不能小于 60: " + id);
            }
            String action = requiredAttr(timeout, "action", id, "timeout");
            if (!TIMEOUT_ACTIONS.contains(action)) {
                throw validation("eaio:timeout action 非法: " + id);
            }
            Integer remind = optionalInt(timeout, "remindIntervalSeconds", id, "timeout");
            if ("REMIND".equals(action) && remind == null) {
                throw validation("eaio:timeout REMIND 必须配置 remindIntervalSeconds: " + id);
            }
            if (remind != null && remind < 60) {
                throw validation("eaio:timeout remindIntervalSeconds 不能小于 60: " + id);
            }
            node.setTimeoutSeconds(seconds);
            node.setTimeoutAction(action);
            node.setRemindIntervalSeconds(remind);
        }

        Element sod = parsed.get("sod");
        if (sod != null) {
            String permissionCode = requiredAttr(sod, "permissionCode", id, "sod");
            if (permissionCode.length() > 128) {
                throw validation("eaio:sod permissionCode 超过 128 字符: " + id);
            }
            node.setSodPermissionCode(permissionCode);
        }

        applyForm(ctx, parsed.get("form"), node);
        ctx.nodes.put(id, node);
        ctx.nodeElements.add(element);
    }

    private void parseGateway(ParseContext ctx, Element element, String nodeType, String parentKey) {
        String id = registerElement(ctx, element, element.getLocalName());
        ProcessNode node = newNode(ctx, id, element, nodeType, parentKey);
        extensionElements(element, false);
        String defaultFlow = attr(element, "default");
        if (defaultFlow != null && !defaultFlow.isBlank()) {
            if (!"EXCLUSIVE_GATEWAY".equals(nodeType)) {
                throw validation("仅排他网关支持 default 属性: " + id);
            }
        }
        ctx.nodes.put(id, node);
        ctx.nodeElements.add(element);
    }

    private void parseSubProcess(ParseContext ctx, Element element, String parentKey) {
        if (parentKey != null) {
            throw validation("不支持多级子流程嵌套");
        }
        String id = registerElement(ctx, element, "subProcess");
        ProcessNode node = newNode(ctx, id, element, "SUB_PROCESS", null);
        ctx.nodes.put(id, node);
        ctx.nodeElements.add(element);
        parseProcessChildren(ctx, element, id, true);
    }

    private void parseEndEvent(ParseContext ctx, Element element, String parentKey) {
        String id = registerElement(ctx, element, "endEvent");
        ProcessNode node = newNode(ctx, id, element, "END", parentKey);
        extensionElements(element, false);
        ctx.nodes.put(id, node);
        ctx.nodeElements.add(element);
    }

    private void parseFlow(ParseContext ctx, Element element, String parentKey) {
        String id = registerElement(ctx, element, "sequenceFlow");
        String source = requiredAttr(element, "sourceRef", id, "sequenceFlow");
        String target = requiredAttr(element, "targetRef", id, "sequenceFlow");
        FlowInfo flow = new FlowInfo();
        flow.id = id;
        flow.source = source;
        flow.target = target;
        flow.parentKey = parentKey;

        NodeList children = element.getChildNodes();
        boolean conditionSeen = false;
        for (int i = 0; i < children.getLength(); i++) {
            if (!(children.item(i) instanceof Element child)) {
                continue;
            }
            if (!BPMN_NS.equals(child.getNamespaceURI())) {
                throw validation("sequenceFlow 包含不支持的命名空间元素: " + id);
            }
            String local = child.getLocalName();
            if ("conditionExpression".equals(local)) {
                throw conditionError("不接受原生 conditionExpression，请使用 eaio:condition: " + id);
            }
            if (IGNORED_CHILDREN.contains(local)) {
                continue;
            }
            if (!"extensionElements".equals(local)) {
                throw validation("sequenceFlow 包含不支持的元素: " + local);
            }
            List<Element> extChildren = childElements(child);
            for (Element ext : extChildren) {
                if (!EAIO_NS.equals(ext.getNamespaceURI()) || !"condition".equals(ext.getLocalName())) {
                    throw validation("sequenceFlow 仅支持 eaio:condition 扩展: " + id);
                }
                if (conditionSeen) {
                    throw validation("sequenceFlow 只允许一个 eaio:condition: " + id);
                }
                conditionSeen = true;
                String text = ext.getTextContent() == null ? "" : ext.getTextContent().trim();
                if (text.isEmpty()) {
                    throw conditionError("eaio:condition 不能为空: " + id);
                }
                flow.conditionJson = text;
            }
        }
        ctx.flows.add(flow);
    }

    private String registerElement(ParseContext ctx, Element element, String kind) {
        String id = requiredId(element, kind);
        if (!ctx.allIds.add(id)) {
            throw validation("BPMN 元素 id 重复: " + id);
        }
        return id;
    }

    private ProcessNode newNode(ParseContext ctx, String id, Element element, String nodeType, String parentKey) {
        ProcessNode node = new ProcessNode();
        node.setNodeKey(id);
        String name = attr(element, "name");
        if (name == null || name.isBlank()) {
            name = id;
        }
        if (name.length() > 128) {
            throw validation("节点名称超过 128 字符: " + id);
        }
        node.setNodeName(name);
        node.setNodeType(nodeType);
        node.setParentNodeKey(parentKey);
        node.setMultiInstanceMode("NONE");
        node.setSortOrder(ctx.sortOrder++);
        return node;
    }

    private List<Element> extensionElements(Element element, boolean allow) {
        List<Element> result = new ArrayList<>();
        NodeList children = element.getChildNodes();
        for (int i = 0; i < children.getLength(); i++) {
            if (!(children.item(i) instanceof Element child)) {
                continue;
            }
            if (!BPMN_NS.equals(child.getNamespaceURI())) {
                throw validation("不支持的命名空间子元素: " + child.getNodeName());
            }
            String local = child.getLocalName();
            if (IGNORED_CHILDREN.contains(local)) {
                continue;
            }
            if ("extensionElements".equals(local)) {
                if (!allow) {
                    throw validation("该元素不支持 extensionElements: " + element.getLocalName());
                }
                result.add(child);
            } else {
                throw validation("不支持的元素子节点: " + local);
            }
        }
        return result;
    }

    private Map<String, Element> parseExtensions(ParseContext ctx, List<Element> extensionContainers,
            Set<String> allowedNames, String nodeId) {
        Map<String, Element> parsed = new LinkedHashMap<>();
        for (Element container : extensionContainers) {
            for (Element ext : childElements(container)) {
                if (!EAIO_NS.equals(ext.getNamespaceURI())) {
                    throw validation("不支持的业务扩展命名空间: " + ext.getNodeName() + " (" + nodeId + ")");
                }
                String name = ext.getLocalName();
                if (!allowedNames.contains(name)) {
                    throw validation("不支持的业务扩展: " + name + " (" + nodeId + ")");
                }
                if (parsed.put(name, ext) != null) {
                    throw validation("业务扩展重复: " + name + " (" + nodeId + ")");
                }
            }
        }
        return parsed;
    }

    private void applyForm(ParseContext ctx, Element form, ProcessNode node) {
        if (form == null) {
            return;
        }
        String templateKey = requiredAttr(form, "templateKey", node.getNodeKey(), "form");
        if (templateKey.length() > 64) {
            throw validation("eaio:form templateKey 超过 64 字符: " + node.getNodeKey());
        }
        ctx.formTemplateKeys.put(node.getNodeKey(), templateKey);
    }

    private void validateGraph(ParseContext ctx, Map<String, SchemaProperty> properties) {
        Map<String, List<FlowInfo>> byParent = new HashMap<>();
        for (FlowInfo flow : ctx.flows) {
            ProcessNode source = ctx.nodes.get(flow.source);
            ProcessNode target = ctx.nodes.get(flow.target);
            String scope = flow.parentKey == null ? "<root>" : flow.parentKey;
            if (source == null || !Objects.equals(source.getParentNodeKey(), flow.parentKey)) {
                throw validation("sequenceFlow 源节点不存在或不在同一层级: " + flow.id);
            }
            if (target == null || !Objects.equals(target.getParentNodeKey(), flow.parentKey)) {
                throw validation("sequenceFlow 目标节点不存在或不在同一层级: " + flow.id);
            }
            byParent.computeIfAbsent(scope, k -> new ArrayList<>()).add(flow);
        }

        long startCount = ctx.nodes.values().stream().filter(n -> "START".equals(n.getNodeType())).count();
        if (startCount != 1) {
            throw validation("流程必须且只能有一个 startEvent");
        }
        List<ProcessNode> roots = nodesInScope(ctx, null);
        requireEnd(roots, "顶层流程");
        checkAcyclic(roots, byParent.getOrDefault("<root>", List.of()));
        checkReachability(roots, byParent.getOrDefault("<root>", List.of()), "顶层流程");

        for (ProcessNode node : ctx.nodes.values()) {
            if ("EXCLUSIVE_GATEWAY".equals(node.getNodeType())) {
                List<FlowInfo> outgoing = outgoingOf(ctx, node.getNodeKey());
                if (outgoing.size() < 2) {
                    throw validation("排他网关出边至少 2 条: " + node.getNodeKey());
                }
            }
            if ("PARALLEL_GATEWAY".equals(node.getNodeType())) {
                List<FlowInfo> outgoing = outgoingOf(ctx, node.getNodeKey());
                List<FlowInfo> incoming = incomingOf(ctx, node.getNodeKey());
                if (outgoing.isEmpty() || incoming.isEmpty()) {
                    throw validation("并行网关必须有入边和出边: " + node.getNodeKey());
                }
            }
            if ("SUB_PROCESS".equals(node.getNodeType())) {
                List<ProcessNode> innerNodes = nodesInScope(ctx, node.getNodeKey());
                if (innerNodes.isEmpty()) {
                    throw validation("子流程不能为空: " + node.getNodeKey());
                }
                if (innerNodes.stream().noneMatch(n -> "END".equals(n.getNodeType()))) {
                    throw validation("子流程必须包含 endEvent: " + node.getNodeKey());
                }
                List<FlowInfo> innerFlows = byParent.getOrDefault(node.getNodeKey(), List.of());
                checkAcyclic(innerNodes, innerFlows);
                checkReachability(innerNodes, innerFlows, "子流程 " + node.getNodeKey());
            }
        }

        validateExclusiveGateways(ctx, properties);
    }

    private void validateExclusiveGateways(ParseContext ctx, Map<String, SchemaProperty> properties) {
        for (ProcessNode node : ctx.nodes.values()) {
            if (!"EXCLUSIVE_GATEWAY".equals(node.getNodeType())) {
                continue;
            }
            Element element = elementFor(ctx, node.getNodeKey());
            String defaultId = attr(element, "default");
            List<FlowInfo> outgoing = outgoingOf(ctx, node.getNodeKey());
            FlowInfo defaultFlow = null;
            if (defaultId != null && !defaultId.isBlank()) {
                for (FlowInfo flow : outgoing) {
                    if (flow.id.equals(defaultId)) {
                        defaultFlow = flow;
                        break;
                    }
                }
                if (defaultFlow == null) {
                    throw validation("排他网关 default 必须指向本网关出边: " + node.getNodeKey());
                }
            }
            for (FlowInfo flow : outgoing) {
                if (flow == defaultFlow) {
                    if (flow.conditionJson != null) {
                        throw conditionError("默认边不能同时声明 eaio:condition: " + flow.id);
                    }
                    flow.isDefault = true;
                    flow.conditionJson = "{\"default\":true}";
                } else {
                    if (flow.conditionJson == null) {
                        throw conditionError("排他网关出边缺少条件且不是默认边: " + flow.id);
                    }
                    validateConditionText(flow.conditionJson, properties, "sequenceFlow " + flow.id);
                }
            }
        }
        for (FlowInfo flow : ctx.flows) {
            ProcessNode source = ctx.nodes.get(flow.source);
            if (flow.conditionJson == null || "EXCLUSIVE_GATEWAY".equals(source.getNodeType())) {
                continue;
            }
            throw conditionError("仅排他网关出边允许声明条件: " + flow.id);
        }
    }

    private Element elementFor(ParseContext ctx, String nodeKey) {
        int index = 0;
        for (ProcessNode node : ctx.nodes.values()) {
            if (node.getNodeKey().equals(nodeKey)) {
                return ctx.nodeElements.get(index);
            }
            index++;
        }
        throw new IllegalStateException("node element not found: " + nodeKey);
    }

    private List<FlowInfo> outgoingOf(ParseContext ctx, String nodeKey) {
        return ctx.flows.stream().filter(f -> f.source.equals(nodeKey)).toList();
    }

    private List<FlowInfo> incomingOf(ParseContext ctx, String nodeKey) {
        return ctx.flows.stream().filter(f -> f.target.equals(nodeKey)).toList();
    }

    private List<ProcessNode> nodesInScope(ParseContext ctx, String parentKey) {
        return ctx.nodes.values().stream()
                .filter(n -> Objects.equals(n.getParentNodeKey(), parentKey))
                .sorted(Comparator.comparing(ProcessNode::getSortOrder))
                .toList();
    }

    private void requireEnd(List<ProcessNode> nodes, String label) {
        boolean found = nodes.stream().anyMatch(n -> "END".equals(n.getNodeType()));
        if (!found) {
            throw validation(label + "必须包含至少一个 endEvent");
        }
    }

    private void checkAcyclic(List<ProcessNode> nodes, List<FlowInfo> flows) {
        Map<String, List<String>> adjacency = new HashMap<>();
        for (FlowInfo flow : flows) {
            adjacency.computeIfAbsent(flow.source, k -> new ArrayList<>()).add(flow.target);
        }
        Map<String, Integer> color = new HashMap<>();
        for (ProcessNode node : nodes) {
            if (hasCycle(node.getNodeKey(), adjacency, color)) {
                throw validation("流程图中存在环（不支持非网关回边/循环）: " + node.getNodeKey());
            }
        }
    }

    private boolean hasCycle(String key, Map<String, List<String>> adjacency, Map<String, Integer> color) {
        Integer state = color.get(key);
        if (state != null && state == 1) {
            return true;
        }
        if (state != null && state == 2) {
            return false;
        }
        color.put(key, 1);
        for (String next : adjacency.getOrDefault(key, List.of())) {
            if (hasCycle(next, adjacency, color)) {
                return true;
            }
        }
        color.put(key, 2);
        return false;
    }

    private void checkReachability(List<ProcessNode> nodes, List<FlowInfo> flows, String label) {
        Map<String, List<String>> forward = new HashMap<>();
        Map<String, List<String>> backward = new HashMap<>();
        for (FlowInfo flow : flows) {
            forward.computeIfAbsent(flow.source, k -> new ArrayList<>()).add(flow.target);
            backward.computeIfAbsent(flow.target, k -> new ArrayList<>()).add(flow.source);
        }
        List<String> starts = nodes.stream().filter(n -> "START".equals(n.getNodeType()))
                .map(ProcessNode::getNodeKey).toList();
        Set<String> reachable;
        if (!starts.isEmpty()) {
            reachable = bfs(starts, forward);
        } else {
            Set<String> hasIncoming = new HashSet<>();
            for (FlowInfo flow : flows) {
                hasIncoming.add(flow.target);
            }
            List<String> entries = nodes.stream().map(ProcessNode::getNodeKey)
                    .filter(k -> !hasIncoming.contains(k)).toList();
            if (entries.isEmpty()) {
                throw validation(label + "缺少入口节点");
            }
            reachable = bfs(entries, forward);
        }
        Set<String> ends = new LinkedHashSet<>();
        for (ProcessNode node : nodes) {
            if ("END".equals(node.getNodeType())) {
                ends.add(node.getNodeKey());
            }
        }
        Set<String> canReachEnd = bfs(ends, backward);
        for (ProcessNode node : nodes) {
            if (!reachable.contains(node.getNodeKey())) {
                throw validation(label + "存在不可达节点: " + node.getNodeKey());
            }
            if ("START".equals(node.getNodeType())) {
                continue;
            }
            if (!canReachEnd.contains(node.getNodeKey())) {
                throw validation(label + "存在无法到达 endEvent 的节点: " + node.getNodeKey());
            }
        }
    }

    private Set<String> bfs(Collection<String> starts, Map<String, List<String>> adjacency) {
        Set<String> visited = new LinkedHashSet<>();
        Deque<String> queue = new ArrayDeque<>(starts);
        visited.addAll(starts);
        while (!queue.isEmpty()) {
            String current = queue.poll();
            for (String next : adjacency.getOrDefault(current, List.of())) {
                if (visited.add(next)) {
                    queue.add(next);
                }
            }
        }
        return visited;
    }

    private List<ProcessCondition> buildConditions(ParseContext ctx, Map<String, SchemaProperty> properties) {
        List<ProcessCondition> result = new ArrayList<>();
        List<ProcessNode> gateways = ctx.nodes.values().stream()
                .filter(n -> "EXCLUSIVE_GATEWAY".equals(n.getNodeType()))
                .sorted(Comparator.comparing(ProcessNode::getSortOrder))
                .toList();
        for (ProcessNode gateway : gateways) {
            List<FlowInfo> outgoing = outgoingOf(ctx, gateway.getNodeKey());
            int flowOrder = 0;
            for (FlowInfo flow : outgoing) {
                ProcessCondition condition = new ProcessCondition();
                condition.setSourceNodeKey(gateway.getNodeKey());
                condition.setTargetNodeKey(flow.target);
                condition.setConditionJson(flow.conditionJson);
                condition.setExprText("__cond_" + gateway.getNodeKey() + " == '" + flow.target + "'");
                condition.setSortOrder(flowOrder++);
                condition.setIsDefault(flow.isDefault);
                result.add(condition);
            }
        }
        return result;
    }

    private String buildDeployXml(Document document, ParseContext ctx) {
        Element root = document.getDocumentElement();
        if (!root.hasAttributeNS(XMLConstants.XMLNS_ATTRIBUTE_NS_URI, "xsi")) {
            root.setAttributeNS(XMLConstants.XMLNS_ATTRIBUTE_NS_URI, "xmlns:xsi", XSI_NS);
        }
        stripForeignContent(root);
        removeExtensionElements(root);

        Map<String, FlowInfo> flowsById = new HashMap<>();
        for (FlowInfo flow : ctx.flows) {
            flowsById.put(flow.id, flow);
        }
        List<Element> flowElements = new ArrayList<>();
        collectElementsByLocalName(root, "sequenceFlow", flowElements);
        for (Element flowElement : flowElements) {
            String id = attr(flowElement, "id");
            FlowInfo flow = flowsById.get(id);
            if (flow == null || flow.isDefault) {
                continue;
            }
            ProcessNode source = ctx.nodes.get(flow.source);
            if (source == null || !"EXCLUSIVE_GATEWAY".equals(source.getNodeType())) {
                continue;
            }
            String prefix = flowElement.getPrefix();
            String qname = prefix == null ? "conditionExpression" : prefix + ":conditionExpression";
            Element condition = document.createElementNS(BPMN_NS, qname);
            condition.setAttributeNS(XSI_NS, "xsi:type", "tFormalExpression");
            condition.setTextContent("${__cond_" + flow.source + " == '" + flow.target + "'}");
            flowElement.appendChild(condition);
        }
        Element process = ctx.process;
        if (!"true".equals(attr(process, "isExecutable"))) {
            process.setAttribute("isExecutable", "true");
        }
        try {
            TransformerFactory factory = TransformerFactory.newInstance();
            factory.setFeature(XMLConstants.FEATURE_SECURE_PROCESSING, true);
            try {
                factory.setAttribute(XMLConstants.ACCESS_EXTERNAL_DTD, "");
                factory.setAttribute(XMLConstants.ACCESS_EXTERNAL_SCHEMA, "");
            } catch (IllegalArgumentException ignored) {
                log.debug("TransformerFactory 不支持外部 DTD/Schema 访问限制属性，依赖安全处理特性", ignored);
            }
            Transformer transformer = factory.newTransformer();
            transformer.setOutputProperty(OutputKeys.ENCODING, "UTF-8");
            transformer.setOutputProperty(OutputKeys.OMIT_XML_DECLARATION, "no");
            StringWriter writer = new StringWriter();
            transformer.transform(new DOMSource(document), new StreamResult(writer));
            return writer.toString();
        } catch (TransformerException e) {
            throw new SystemException("BPMN 部署 XML 生成失败", e);
        }
    }

    private void stripForeignContent(Element element) {
        NamedNodeMap attributes = element.getAttributes();
        List<Attr> toRemove = new ArrayList<>();
        for (int i = 0; i < attributes.getLength(); i++) {
            Attr attr = (Attr) attributes.item(i);
            String ns = attr.getNamespaceURI();
            if (ns != null && !XMLConstants.XMLNS_ATTRIBUTE_NS_URI.equals(ns) && !XSI_NS.equals(ns)
                    && !XMLConstants.XML_NS_URI.equals(ns)) {
                toRemove.add(attr);
            }
        }
        for (Attr attr : toRemove) {
            element.removeAttributeNode(attr);
        }
        List<Element> children = childElements(element);
        for (Element child : children) {
            if (!BPMN_NS.equals(child.getNamespaceURI())) {
                element.removeChild(child);
            } else {
                stripForeignContent(child);
            }
        }
    }

    private void removeExtensionElements(Element element) {
        List<Element> children = childElements(element);
        for (Element child : children) {
            if (BPMN_NS.equals(child.getNamespaceURI()) && "extensionElements".equals(child.getLocalName())) {
                element.removeChild(child);
            } else {
                removeExtensionElements(child);
            }
        }
    }

    private void collectElementsByLocalName(Element element, String localName, List<Element> result) {
        for (Element child : childElements(element)) {
            if (BPMN_NS.equals(child.getNamespaceURI()) && localName.equals(child.getLocalName())) {
                result.add(child);
            }
            collectElementsByLocalName(child, localName, result);
        }
    }

    private static List<Element> childElements(Element element) {
        List<Element> result = new ArrayList<>();
        NodeList nodes = element.getChildNodes();
        for (int i = 0; i < nodes.getLength(); i++) {
            if (nodes.item(i) instanceof Element child) {
                result.add(child);
            }
        }
        return result;
    }

    private List<Element> bpmnChildren(Element parent, Set<String> allowedLocalNames, Set<String> ignoredLocalNames) {
        List<Element> result = new ArrayList<>();
        for (Element child : childElements(parent)) {
            if (!BPMN_NS.equals(child.getNamespaceURI())) {
                continue;
            }
            String local = child.getLocalName();
            if (ignoredLocalNames.contains(local)) {
                continue;
            }
            if (!allowedLocalNames.contains(local)) {
                throw validation("definitions 包含不支持的 BPMN 元素: " + local);
            }
            result.add(child);
        }
        return result;
    }

    private String requiredId(Element element, String kind) {
        String id = attr(element, "id");
        if (id == null || !ID_PATTERN.matcher(id).matches() || id.length() > 64) {
            throw validation(kind + " 的 id 非法（仅允许字母、数字、下划线且不超过 64 字符）");
        }
        return id;
    }

    private String requiredAttr(Element element, String name, String nodeId, String extension) {
        String value = attr(element, name);
        if (value == null || value.isBlank()) {
            throw validation("eaio:" + extension + " 缺少 " + name + " (" + nodeId + ")");
        }
        return value.trim();
    }

    private Integer requiredInt(Element element, String name, String nodeId, String extension) {
        String raw = requiredAttr(element, name, nodeId, extension);
        try {
            return Integer.parseInt(raw);
        } catch (NumberFormatException e) {
            throw validation("eaio:" + extension + " 的 " + name + " 必须是整数 (" + nodeId + ")");
        }
    }

    private Integer optionalInt(Element element, String name, String nodeId, String extension) {
        String raw = attr(element, name);
        if (raw == null || raw.isBlank()) {
            return null;
        }
        try {
            return Integer.parseInt(raw.trim());
        } catch (NumberFormatException e) {
            throw validation("eaio:" + extension + " 的 " + name + " 必须是整数 (" + nodeId + ")");
        }
    }

    private static String attr(Element element, String name) {
        return element.hasAttribute(name) ? element.getAttribute(name) : null;
    }

    private record SchemaProperty(String type) {
    }

    private Map<String, SchemaProperty> validateVariableSchema(Map<String, Object> schema) {
        if (schema == null || schema.isEmpty()) {
            return Map.of();
        }
        if (schema.containsKey("type") && !"object".equals(schema.get("type"))) {
            throw validation("variable_schema 顶层 type 必须为 object");
        }
        Object propertiesRaw = schema.get("properties");
        if (propertiesRaw == null) {
            return Map.of();
        }
        if (!(propertiesRaw instanceof Map<?, ?> properties)) {
            throw validation("variable_schema.properties 必须是对象");
        }
        Map<String, SchemaProperty> result = new LinkedHashMap<>();
        for (Map.Entry<?, ?> entry : properties.entrySet()) {
            String field = String.valueOf(entry.getKey());
            if (!(entry.getValue() instanceof Map<?, ?> propertySchema)) {
                throw validation("variable_schema 字段定义必须是对象: " + field);
            }
            Object typeRaw = propertySchema.get("type");
            if (!(typeRaw instanceof String type) || !SCALAR_TYPES.contains(type)) {
                throw validation("variable_schema 字段类型必须是 string/number/integer/boolean: " + field);
            }
            result.put(field, new SchemaProperty(type));
        }
        Object requiredRaw = schema.get("required");
        if (requiredRaw != null) {
            if (!(requiredRaw instanceof List<?> required)) {
                throw validation("variable_schema.required 必须是数组");
            }
            for (Object item : required) {
                if (!(item instanceof String field) || !result.containsKey(field)) {
                    throw validation("variable_schema.required 引用了未声明字段: " + item);
                }
            }
        }
        return result;
    }

    private void validateConditionText(String text, Map<String, SchemaProperty> properties, String location) {
        Map<String, Object> condition;
        try {
            condition = JsonUtils.toMap(text);
        } catch (JsonException e) {
            throw conditionError(location + " 的条件不是合法 JSON 对象");
        }
        if (condition == null) {
            throw conditionError(location + " 的条件必须是 JSON 对象");
        }
        validateConditionNode(condition, properties, location, 1);
    }

    private void validateAssigneeConfig(String assigneeType, Map<String, Object> config, String nodeId) {
        switch (assigneeType) {
            case "USER" -> {
                Object raw = config.get("userIds");
                if (!(raw instanceof List<?> ids) || ids.isEmpty()) {
                    throw validation("USER 类型缺少有效的 userIds: " + nodeId);
                }
                for (Object item : ids) {
                    if (item instanceof java.math.BigInteger big && big.signum() > 0) {
                        continue;
                    }
                    if (item instanceof Number number && number.longValue() > 0) {
                        continue;
                    }
                    throw validation("USER 类型的 userIds 必须为正整数数组: " + nodeId);
                }
            }
            case "ORG_MANAGER" -> {
                Object raw = config.get("levelsUp");
                if (raw != null) {
                    Integer levelsUp = integerValue(raw, nodeId, "ORG_MANAGER 的 levelsUp");
                    if (levelsUp < 1 || levelsUp > 6) {
                        throw validation("ORG_MANAGER 的 levelsUp 必须在 1 到 6 之间: " + nodeId);
                    }
                }
            }
            case "ROLE" -> {
                Object raw = config.get("roleCode");
                if (!(raw instanceof String roleCode) || roleCode.isBlank()) {
                    throw validation("ROLE 类型缺少 roleCode: " + nodeId);
                }
                validateOrgScope(config, nodeId);
            }
            case "POSITION_LEVEL" -> {
                Object raw = config.get("minLevel");
                if (raw == null) {
                    throw validation("POSITION_LEVEL 类型缺少 minLevel: " + nodeId);
                }
                Integer minLevel = integerValue(raw, nodeId, "POSITION_LEVEL 的 minLevel");
                if (minLevel < 1 || minLevel > 99) {
                    throw validation("POSITION_LEVEL 的 minLevel 必须在 1 到 99 之间: " + nodeId);
                }
                validateOrgScope(config, nodeId);
            }
            case "INITIATOR" -> {
            }
            default -> throw validation("userTask 办理人类型非法: " + nodeId);
        }
    }

    private void validateOrgScope(Map<String, Object> config, String nodeId) {
        Object raw = config.get("orgScope");
        if (raw == null) {
            return;
        }
        if (!(raw instanceof String scope) || !Set.of("ORG", "ORG_SUBTREE", "GROUP").contains(scope)) {
            throw validation("orgScope 非法，仅支持 ORG/ORG_SUBTREE/GROUP: " + nodeId);
        }
    }

    private Integer integerValue(Object raw, String nodeId, String label) {
        if (raw instanceof Integer value) {
            return value;
        }
        if (raw instanceof Long value && value >= Integer.MIN_VALUE && value <= Integer.MAX_VALUE) {
            return value.intValue();
        }
        throw validation(label + " 必须是整数: " + nodeId);
    }

    private void validateConditionNode(Map<String, Object> node, Map<String, SchemaProperty> properties,
            String location, int level) {
        boolean hasAll = node.containsKey("all");
        boolean hasAny = node.containsKey("any");
        boolean hasNot = node.containsKey("not");
        if (hasAll || hasAny || hasNot) {
            if (level > 3) {
                throw conditionError(location + " 条件嵌套深度超过 3 层");
            }
            int groupCount = (hasAll ? 1 : 0) + (hasAny ? 1 : 0) + (hasNot ? 1 : 0);
            if (groupCount > 1) {
                throw conditionError(location + " 条件不能同时包含 all、any、not");
            }
            if (hasNot) {
                Object sub = node.get("not");
                if (!(sub instanceof Map<?, ?> subMap)) {
                    throw conditionError(location + " not 条件必须是对象");
                }
                validateConditionNode(stringKeyMap(subMap), properties, location, level + 1);
                return;
            }
            Object groupRaw = hasAll ? node.get("all") : node.get("any");
            if (!(groupRaw instanceof List<?> group) || group.isEmpty()) {
                throw conditionError(location + " 条件组必须是非空数组");
            }
            for (Object item : group) {
                if (!(item instanceof Map<?, ?> itemMap)) {
                    throw conditionError(location + " 条件组元素必须是对象");
                }
                validateConditionNode(stringKeyMap(itemMap), properties, location, level + 1);
            }
            return;
        }
        Object fieldRaw = node.get("field");
        Object opRaw = node.get("op");
        if (!(fieldRaw instanceof String field) || field.isBlank()) {
            throw conditionError(location + " 条件缺少 field");
        }
        if (!(opRaw instanceof String op) || !OPS.contains(op)) {
            throw conditionError(location + " 条件运算符非法: " + opRaw);
        }
        SchemaProperty property = properties.get(field);
        if (property == null) {
            throw conditionError(location + " 条件字段未在 variable_schema 中声明: " + field);
        }
        if ("IS_NULL".equals(op) || "NOT_NULL".equals(op)) {
            return;
        }
        if ("BETWEEN".equals(op)) {
            if (node.containsKey("min") || node.containsKey("max")) {
                if (!node.containsKey("min") || !node.containsKey("max")) {
                    throw conditionError(location + " BETWEEN 必须同时提供 min 与 max");
                }
                requireValueType(node.get("min"), property.type(), location, field);
                requireValueType(node.get("max"), property.type(), location, field);
                return;
            }
            Object value = node.get("value");
            if (!(value instanceof List<?> range) || range.size() != 2) {
                throw conditionError(location + " BETWEEN 的 value 必须是两个元素的数组");
            }
            requireValueType(range.get(0), property.type(), location, field);
            requireValueType(range.get(1), property.type(), location, field);
            return;
        }
        if (!node.containsKey("value")) {
            throw conditionError(location + " 条件缺少 value: " + field);
        }
        Object value = node.get("value");
        if ("IN".equals(op) || "NOT_IN".equals(op)) {
            if (!(value instanceof List<?> values) || values.isEmpty()) {
                throw conditionError(location + " " + op + " 的 value 必须是非空数组: " + field);
            }
            for (Object item : values) {
                requireValueType(item, property.type(), location, field);
            }
            return;
        }
        requireValueType(value, property.type(), location, field);
    }

    private void requireValueType(Object value, String schemaType, String location, String field) {
        boolean ok = switch (schemaType) {
            case "string" -> value instanceof String;
            case "number" -> value instanceof Number;
            case "integer" -> value instanceof Integer || value instanceof Long || value instanceof Short
                    || value instanceof Byte || (value instanceof java.math.BigInteger);
            case "boolean" -> value instanceof Boolean;
            default -> false;
        };
        if (!ok) {
            throw conditionError(location + " 条件值与变量类型不兼容: " + field + " 期望 " + schemaType);
        }
    }

    private Map<String, Object> stringKeyMap(Map<?, ?> raw) {
        Map<String, Object> result = new LinkedHashMap<>();
        for (Map.Entry<?, ?> entry : raw.entrySet()) {
            result.put(String.valueOf(entry.getKey()), entry.getValue());
        }
        return result;
    }

    private DocumentBuilderFactory secureDocumentBuilderFactory() throws ParserConfigurationException {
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
        return factory;
    }

    private static String rootMessage(Throwable error) {
        Throwable current = error;
        while (current.getCause() != null && current.getCause() != current) {
            current = current.getCause();
        }
        String message = current.getMessage();
        return message == null ? current.getClass().getSimpleName() : message;
    }

    private static BusinessException validation(String message) {
        return new BusinessException(WorkflowErrorCode.WF_DEFINITION_VALIDATION_FAILED, message);
    }

    private static BusinessException conditionError(String message) {
        return new BusinessException(WorkflowErrorCode.WF_CONDITION_INVALID, message);
    }

    private static final class ThrowingErrorHandler implements ErrorHandler {
        @Override
        public void warning(SAXParseException exception) {
        }

        @Override
        public void error(SAXParseException exception) throws SAXException {
            throw exception;
        }

        @Override
        public void fatalError(SAXParseException exception) throws SAXException {
            throw exception;
        }
    }
}
