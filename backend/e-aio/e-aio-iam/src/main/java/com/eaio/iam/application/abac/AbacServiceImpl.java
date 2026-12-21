package com.eaio.iam.application.abac;

import com.baomidou.mybatisplus.core.conditions.query.LambdaQueryWrapper;
import com.baomidou.mybatisplus.core.conditions.update.LambdaUpdateWrapper;
import com.baomidou.mybatisplus.extension.plugins.pagination.Page;
import com.eaio.common.api.PageResult;
import com.eaio.common.exception.BusinessException;
import com.eaio.common.exception.JsonException;
import com.eaio.common.id.IdGenerator;
import com.eaio.common.json.JsonUtils;
import com.eaio.iam.api.IamErrorCode;
import com.eaio.iam.api.dto.AbacPolicyDTO;
import com.eaio.iam.api.dto.AbacPolicyQuery;
import com.eaio.iam.api.dto.AbacPolicySaveCmd;
import com.eaio.iam.api.dto.AbacTestCmd;
import com.eaio.iam.api.dto.AbacTestResult;
import com.eaio.iam.application.context.TenantContextHolder;
import com.eaio.iam.infrastructure.persistence.entity.AbacPolicy;
import com.eaio.iam.infrastructure.persistence.entity.OrgNode;
import com.eaio.iam.infrastructure.persistence.entity.SysUser;
import com.eaio.iam.infrastructure.persistence.entity.UserOrg;
import com.eaio.iam.infrastructure.persistence.mapper.AbacPolicyMapper;
import com.eaio.iam.infrastructure.persistence.mapper.OrgNodeMapper;
import com.eaio.iam.infrastructure.persistence.mapper.SysUserMapper;
import com.eaio.iam.infrastructure.persistence.mapper.UserOrgMapper;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.boot.autoconfigure.condition.ConditionalOnProperty;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.math.BigDecimal;
import java.net.InetAddress;
import java.net.UnknownHostException;
import java.time.Instant;
import java.util.ArrayList;
import java.util.Collection;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Set;
import java.util.regex.Pattern;

@Service
@ConditionalOnProperty(name = "spring.datasource.url")
public class AbacServiceImpl {

    private static final Logger LOG = LoggerFactory.getLogger(AbacServiceImpl.class);
    private static final Set<String> NAMESPACES = Set.of("subject", "resource", "action", "env");
    private static final Set<String> SECTIONS = Set.of("all", "any", "none");
    private static final Set<String> OPERATORS = Set.of(
            "EQ", "NE", "GT", "GTE", "LT", "LTE", "IN", "NOT_IN", "BETWEEN",
            "CONTAINS", "STARTS_WITH", "ENDS_WITH", "EXISTS", "IN_CIDR");
    private static final Set<String> PREDICATE_KEYS = Set.of("attr", "op", "value");
    private static final Pattern IPV4 = Pattern.compile("^\\d{1,3}(\\.\\d{1,3}){3}$");
    private static final Pattern IPV6 = Pattern.compile("^[0-9a-fA-F:.]+$");

    private final AbacPolicyMapper policyMapper;
    private final SysUserMapper userMapper;
    private final UserOrgMapper userOrgMapper;
    private final OrgNodeMapper orgNodeMapper;
    private final IdGenerator idGenerator;
    private final int maxPolicies;

    public AbacServiceImpl(AbacPolicyMapper policyMapper, SysUserMapper userMapper,
                           UserOrgMapper userOrgMapper, OrgNodeMapper orgNodeMapper,
                           IdGenerator idGenerator,
                           @Value("${eaio.iam.abac.max-policies:200}") int maxPolicies) {
        this.policyMapper = policyMapper;
        this.userMapper = userMapper;
        this.userOrgMapper = userOrgMapper;
        this.orgNodeMapper = orgNodeMapper;
        this.idGenerator = idGenerator;
        this.maxPolicies = maxPolicies <= 0 ? 200 : maxPolicies;
    }

    public PageResult<AbacPolicyDTO> getPage(AbacPolicyQuery query) {
        int pageNum = Math.max(1, query == null ? 1 : query.pageNum());
        int pageSize = Math.min(200, Math.max(1, query == null ? 20 : query.pageSize()));
        LambdaQueryWrapper<AbacPolicy> wrapper = new LambdaQueryWrapper<AbacPolicy>()
                .eq(AbacPolicy::getDeleted, false);
        if (query != null) {
            if (query.keyword() != null && !query.keyword().isBlank()) {
                String keyword = query.keyword().trim();
                wrapper.and(w -> w.like(AbacPolicy::getCode, keyword)
                        .or().like(AbacPolicy::getName, keyword));
            }
            if (query.resourceCode() != null && !query.resourceCode().isBlank()) {
                wrapper.eq(AbacPolicy::getResourceCode, query.resourceCode().trim());
            }
            if (query.effect() != null && !query.effect().isBlank()) {
                wrapper.eq(AbacPolicy::getEffect, query.effect().trim().toUpperCase(Locale.ROOT));
            }
            if (query.enabled() != null) {
                wrapper.eq(AbacPolicy::getStatus, query.enabled() ? "ENABLED" : "DISABLED");
            }
            applyOrder(wrapper, query.orderBy());
        } else {
            wrapper.orderByDesc(AbacPolicy::getPriority).orderByAsc(AbacPolicy::getCode);
        }
        Page<AbacPolicy> page = policyMapper.selectPage(new Page<>(pageNum, pageSize), wrapper);
        List<AbacPolicyDTO> records = page.getRecords().stream().map(this::toDto).toList();
        return PageResult.from(pageNum, pageSize, page.getTotal(), records);
    }

    @Transactional
    public long add(AbacPolicySaveCmd cmd) {
        if (cmd == null) {
            throw invalid("ABAC 策略不能为空");
        }
        AbacPolicy policy = new AbacPolicy();
        policy.setId(idGenerator.nextId());
        apply(policy, cmd, true);
        requireUniqueCode(policy.getCode(), policy.getId());
        Instant now = Instant.now();
        Long operator = currentUserId();
        policy.setCreatedAt(now);
        policy.setCreatedBy(operator);
        policy.setUpdatedAt(now);
        policy.setUpdatedBy(operator);
        policy.setVersion(0);
        policy.setDeleted(false);
        policyMapper.insert(policy);
        return policy.getId();
    }

    @Transactional
    public void up(AbacPolicySaveCmd cmd) {
        if (cmd == null || cmd.id() == null) {
            throw invalid("ABAC 策略 id 不能为空");
        }
        AbacPolicy policy = requirePolicy(cmd.id());
        apply(policy, cmd, false);
        requireUniqueCode(policy.getCode(), policy.getId());
        policy.setUpdatedAt(Instant.now());
        policy.setUpdatedBy(currentUserId());
        policyMapper.updateById(policy);
    }

    @Transactional
    public void del(long id) {
        requirePolicy(id);
        policyMapper.update(null, new LambdaUpdateWrapper<AbacPolicy>()
                .eq(AbacPolicy::getId, id)
                .set(AbacPolicy::getDeleted, true)
                .set(AbacPolicy::getUpdatedAt, Instant.now())
                .set(AbacPolicy::getUpdatedBy, currentUserId()));
    }

    public AbacTestResult test(AbacTestCmd cmd) {
        if (cmd == null) {
            throw invalid("试算参数不能为空");
        }
        Map<String, Object> attrs = buildAttributes(cmd);
        if (cmd.policyId() != null) {
            AbacPolicy policy = requirePolicy(cmd.policyId());
            ConditionNode condition = parseCondition(policy.getConditionText());
            boolean matched = matches(condition, attrs);
            boolean deny = "DENY".equalsIgnoreCase(policy.getEffect());
            boolean allowed = deny ? !matched : matched;
            String effect = matched ? policy.getEffect() : "NONE";
            String code = matched ? policy.getCode() : null;
            return new AbacTestResult(allowed, code, effect,
                    List.of(matched ? "POLICY_MATCHED:" + policy.getCode()
                            : "POLICY_NOT_MATCHED:" + policy.getCode()));
        }
        if (cmd.resourceCode() == null || cmd.resourceCode().isBlank()
                || cmd.action() == null || cmd.action().isBlank()) {
            throw invalid("resourceCode 与 action 不能为空");
        }
        String resourceCode = cmd.resourceCode().trim();
        String action = cmd.action().trim();
        List<AbacPolicy> policies = policyMapper.selectList(new LambdaQueryWrapper<AbacPolicy>()
                .eq(AbacPolicy::getDeleted, false)
                .eq(AbacPolicy::getStatus, "ENABLED")
                .eq(AbacPolicy::getResourceCode, resourceCode)
                .and(w -> w.eq(AbacPolicy::getAction, action).or().eq(AbacPolicy::getAction, "*"))
                .orderByDesc(AbacPolicy::getPriority)
                .orderByAsc(AbacPolicy::getCode));
        if (policies.size() > maxPolicies) {
            LOG.warn("ABAC policy count {} exceeds maxPolicies {}", policies.size(), maxPolicies);
            throw new BusinessException(IamErrorCode.PERMISSION_DENIED,
                    "ABAC 策略数量超过上限 " + maxPolicies);
        }
        boolean anyPermit = false;
        String matchedPermitCode = null;
        for (AbacPolicy policy : policies) {
            boolean permit = "PERMIT".equalsIgnoreCase(policy.getEffect());
            if (permit) {
                anyPermit = true;
            }
            if (!matchesPolicy(policy, attrs)) {
                continue;
            }
            if (!permit) {
                return new AbacTestResult(false, policy.getCode(), "DENY",
                        List.of("DENY_POLICY_MATCHED:" + policy.getCode()));
            }
            if (matchedPermitCode == null) {
                matchedPermitCode = policy.getCode();
            }
        }
        if (anyPermit) {
            if (matchedPermitCode != null) {
                return new AbacTestResult(true, matchedPermitCode, "PERMIT",
                        List.of("PERMIT_POLICY_MATCHED:" + matchedPermitCode));
            }
            return new AbacTestResult(false, null, "NONE", List.of("NO_PERMIT_POLICY_MATCHED"));
        }
        return new AbacTestResult(true, null, "NONE", List.of("NO_POLICY"));
    }

    private void apply(AbacPolicy policy, AbacPolicySaveCmd cmd, boolean adding) {
        String code = normalizeRequired(cmd.code(), adding ? null : policy.getCode(), "策略编码不能为空");
        String name = normalizeRequired(cmd.name(), adding ? null : policy.getName(), "策略名称不能为空");
        String resourceCode = normalizeRequired(cmd.resourceCode(),
                adding ? null : policy.getResourceCode(), "资源码不能为空");
        String action = normalizeRequired(cmd.action(), adding ? null : policy.getAction(), "动作不能为空");
        String effectRaw = normalizeRequired(cmd.effect(),
                adding ? null : policy.getEffect(), "策略效果不能为空");
        String effect = effectRaw.toUpperCase(Locale.ROOT);
        if (!"PERMIT".equals(effect) && !"DENY".equals(effect)) {
            throw invalid("策略效果必须为 PERMIT 或 DENY");
        }
        String condition = firstNonBlank(cmd.conditionJson(), cmd.conditionExpression());
        if (condition == null) {
            condition = adding ? null : policy.getConditionText();
        }
        if (condition == null || condition.isBlank()) {
            throw invalid("条件 JSON 不能为空");
        }
        parseCondition(condition);
        policy.setCode(code);
        policy.setName(name);
        policy.setResourceCode(resourceCode);
        policy.setAction(action);
        policy.setEffect(effect);
        policy.setConditionText(condition);
        if (cmd.enabled() != null) {
            policy.setStatus(cmd.enabled() ? "ENABLED" : "DISABLED");
        } else if (adding || policy.getStatus() == null) {
            policy.setStatus("ENABLED");
        }
        if (cmd.priority() != null) {
            policy.setPriority(cmd.priority());
        } else if (adding || policy.getPriority() == null) {
            policy.setPriority(0);
        }
    }

    private void requireUniqueCode(String code, Long id) {
        long count = policyMapper.selectCount(new LambdaQueryWrapper<AbacPolicy>()
                .eq(AbacPolicy::getCode, code)
                .ne(id != null, AbacPolicy::getId, id)
                .eq(AbacPolicy::getDeleted, false));
        if (count > 0) {
            throw invalid("ABAC 策略编码已存在");
        }
    }

    private AbacPolicy requirePolicy(long id) {
        AbacPolicy policy = policyMapper.selectById(id);
        if (policy == null || Boolean.TRUE.equals(policy.getDeleted())) {
            throw invalid("ABAC 策略不存在");
        }
        return policy;
    }

    private AbacPolicyDTO toDto(AbacPolicy policy) {
        return new AbacPolicyDTO(policy.getId(), policy.getCode(), policy.getName(),
                policy.getEffect(), policy.getResourceCode(), policy.getAction(),
                policy.getPriority(), "ENABLED".equals(policy.getStatus()),
                policy.getConditionText(), policy.getConditionText(), null);
    }

    private void applyOrder(LambdaQueryWrapper<AbacPolicy> wrapper, String orderBy) {
        if (orderBy == null || orderBy.isBlank()) {
            wrapper.orderByDesc(AbacPolicy::getPriority).orderByAsc(AbacPolicy::getCode);
            return;
        }
        String spec = orderBy.trim();
        boolean asc = true;
        if (spec.startsWith("-")) {
            asc = false;
            spec = spec.substring(1).trim();
        }
        String[] parts = spec.split(",");
        if (parts.length > 1) {
            asc = "asc".equalsIgnoreCase(parts[1].trim());
            spec = parts[0].trim();
        }
        switch (spec) {
            case "priority" -> {
                if (asc) {
                    wrapper.orderByAsc(AbacPolicy::getPriority);
                } else {
                    wrapper.orderByDesc(AbacPolicy::getPriority);
                }
                wrapper.orderByAsc(AbacPolicy::getCode);
            }
            case "code" -> {
                if (asc) {
                    wrapper.orderByAsc(AbacPolicy::getCode);
                } else {
                    wrapper.orderByDesc(AbacPolicy::getCode);
                }
            }
            case "createdAt", "created_at" -> {
                if (asc) {
                    wrapper.orderByAsc(AbacPolicy::getCreatedAt);
                } else {
                    wrapper.orderByDesc(AbacPolicy::getCreatedAt);
                }
            }
            default -> wrapper.orderByDesc(AbacPolicy::getPriority).orderByAsc(AbacPolicy::getCode);
        }
    }

    private Map<String, Object> buildAttributes(AbacTestCmd cmd) {
        Map<String, Object> attrs = new LinkedHashMap<>();
        if (cmd.userId() != null) {
            enrichSubject(attrs, cmd.userId());
        }
        putNamespace(attrs, "subject", cmd.subjectAttrs());
        putNamespace(attrs, "resource", cmd.resourceAttrs());
        putNamespace(attrs, "env", cmd.envAttrs());
        if (cmd.action() != null) {
            attrs.put("action.name", cmd.action());
            attrs.put("action.code", cmd.action());
        }
        return attrs;
    }

    private void enrichSubject(Map<String, Object> attrs, long userId) {
        SysUser user = userMapper.selectById(userId);
        if (user == null || Boolean.TRUE.equals(user.getDeleted())) {
            throw new BusinessException(IamErrorCode.USER_NOT_FOUND);
        }
        attrs.put("subject.id", user.getId());
        attrs.put("subject.userId", user.getId());
        attrs.put("subject.username", user.getUsername());
        attrs.put("subject.userType", user.getUserType());
        attrs.put("subject.source", user.getSource());
        attrs.put("subject.superAdmin", Boolean.TRUE.equals(user.getSuperAdmin()));
        attrs.put("subject.status", user.getStatus());
        UserOrg org = userOrgMapper.selectOne(new LambdaQueryWrapper<UserOrg>()
                .eq(UserOrg::getUserId, userId)
                .eq(UserOrg::getStatus, "ACTIVE")
                .eq(UserOrg::getDeleted, false)
                .orderByDesc(UserOrg::getIsPrimary)
                .last("LIMIT 1"));
        if (org != null && org.getOrgId() != null) {
            attrs.put("subject.orgId", org.getOrgId());
            OrgNode node = orgNodeMapper.selectById(org.getOrgId());
            if (node != null) {
                attrs.put("subject.orgLevel", node.getLevel());
                attrs.put("subject.orgPath", node.getPath());
                attrs.put("subject.orgLifecycle", node.getLifecycle());
            }
        }
    }

    private void putNamespace(Map<String, Object> attrs, String namespace, Map<String, Object> values) {
        if (values == null) {
            return;
        }
        for (Map.Entry<String, Object> entry : values.entrySet()) {
            String key = entry.getKey();
            if (key == null || key.isBlank()) {
                continue;
            }
            attrs.put(key.indexOf('.') >= 0 ? key : namespace + "." + key, entry.getValue());
        }
    }

    private ConditionNode parseCondition(String conditionText) {
        if (conditionText == null || conditionText.isBlank()) {
            throw invalid("条件 JSON 不能为空");
        }
        Map<String, Object> map;
        try {
            map = JsonUtils.toMap(conditionText);
        } catch (JsonException ex) {
            throw invalid("条件 JSON 解析失败");
        }
        if (map == null) {
            throw invalid("条件 JSON 不能为空");
        }
        return compileNode(map);
    }

    private ConditionNode compileNode(Map<String, Object> map) {
        boolean hasComposite = map.containsKey("all") || map.containsKey("any") || map.containsKey("none");
        boolean hasPredicate = map.containsKey("attr") || map.containsKey("op");
        if (hasComposite && hasPredicate) {
            throw invalid("条件节点不能同时包含组合段与谓词字段");
        }
        if (hasPredicate) {
            for (String key : map.keySet()) {
                if (!PREDICATE_KEYS.contains(key)) {
                    throw invalid("条件谓词包含未知字段: " + key);
                }
            }
            PredicateNode predicate = compilePredicate(map);
            return new ConditionNode(List.<Node>of(predicate), null, null);
        }
        if (!hasComposite) {
            throw invalid("条件节点必须包含 attr/op 或 all/any/none");
        }
        for (String key : map.keySet()) {
            if (!SECTIONS.contains(key)) {
                throw invalid("条件节点包含未知段: " + key);
            }
        }
        List<Node> all = map.containsKey("all") ? compileNodeList(map.get("all"), "all") : null;
        List<Node> any = map.containsKey("any") ? compileNodeList(map.get("any"), "any") : null;
        List<Node> none = map.containsKey("none") ? compileNodeList(map.get("none"), "none") : null;
        return new ConditionNode(all, any, none);
    }

    private List<Node> compileNodeList(Object value, String section) {
        if (!(value instanceof List<?> list)) {
            throw invalid(section + " 必须是数组");
        }
        List<Node> nodes = new ArrayList<>();
        for (Object item : list) {
            if (!(item instanceof Map<?, ?> raw)) {
                throw invalid(section + " 的元素必须是对象");
            }
            Map<String, Object> child = new LinkedHashMap<>();
            for (Map.Entry<?, ?> entry : raw.entrySet()) {
                if (!(entry.getKey() instanceof String key)) {
                    throw invalid(section + " 的元素字段名必须为字符串");
                }
                child.put(key, entry.getValue());
            }
            nodes.add(compileNode(child));
        }
        return List.copyOf(nodes);
    }

    private PredicateNode compilePredicate(Map<String, Object> map) {
        if (!(map.get("attr") instanceof String attr) || attr.isBlank()) {
            throw invalid("条件属性不能为空");
        }
        int dot = attr.indexOf('.');
        if (dot <= 0 || dot >= attr.length() - 1) {
            throw invalid("条件属性必须为 namespace.name 形式: " + attr);
        }
        if (!NAMESPACES.contains(attr.substring(0, dot))) {
            throw invalid("不支持的条件属性命名空间: " + attr);
        }
        if (!(map.get("op") instanceof String opRaw) || opRaw.isBlank()) {
            throw invalid("条件操作符不能为空");
        }
        String op = opRaw.trim().toUpperCase(Locale.ROOT);
        if ("REGEX".equals(op)) {
            throw invalid("不支持 REGEX 操作符（ReDoS 风险）");
        }
        if (!OPERATORS.contains(op)) {
            throw invalid("不支持的条件操作符: " + opRaw);
        }
        Object value = map.get("value");
        validateOperand(op, value);
        return new PredicateNode(attr, op, value);
    }

    private void validateOperand(String op, Object value) {
        switch (op) {
            case "EXISTS" -> {
                if (value != null && !(value instanceof Boolean)) {
                    throw invalid("EXISTS 的 value 必须为布尔值");
                }
            }
            case "IN", "NOT_IN" -> {
                if (!(value instanceof List<?> list) || list.isEmpty()) {
                    throw invalid(op + " 的 value 必须为非空数组");
                }
                for (Object item : list) {
                    if (item == null) {
                        throw invalid(op + " 的 value 不能包含 null");
                    }
                }
            }
            case "BETWEEN" -> {
                if (!(value instanceof List<?> list) || list.size() != 2
                        || list.get(0) == null || list.get(1) == null) {
                    throw invalid("BETWEEN 的 value 必须为两个元素的数组");
                }
                if (compareValues(list.get(0), list.get(1)) == null) {
                    throw invalid("BETWEEN 的边界值不可比较");
                }
            }
            case "CONTAINS", "STARTS_WITH", "ENDS_WITH" -> {
                if (value == null || value instanceof Map<?, ?> || value instanceof List<?>) {
                    throw invalid(op + " 的 value 必须为标量");
                }
            }
            case "IN_CIDR" -> {
                if (value instanceof String cidr) {
                    if (parseCidr(cidr) == null) {
                        throw invalid("非法的 CIDR: " + cidr);
                    }
                } else if (value instanceof List<?> list && !list.isEmpty()) {
                    for (Object item : list) {
                        if (!(item instanceof String cidr) || parseCidr(cidr) == null) {
                            throw invalid("非法的 CIDR: " + item);
                        }
                    }
                } else {
                    throw invalid("IN_CIDR 的 value 必须为 CIDR 字符串或数组");
                }
            }
            case "EQ", "NE" -> {
                if (value == null || value instanceof Map<?, ?> || value instanceof List<?>) {
                    throw invalid(op + " 的 value 必须为非空标量");
                }
            }
            case "GT", "GTE", "LT", "LTE" -> {
                if (value == null || value instanceof Map<?, ?> || value instanceof List<?>
                        || value instanceof Boolean) {
                    throw invalid(op + " 的 value 必须为可比较标量");
                }
            }
            default -> throw invalid("不支持的条件操作符: " + op);
        }
    }

    private boolean matchesPolicy(AbacPolicy policy, Map<String, Object> attrs) {
        try {
            return matches(parseCondition(policy.getConditionText()), attrs);
        } catch (BusinessException ex) {
            LOG.warn("ABAC policy condition invalid, treated as not matched: code={}, message={}",
                    policy.getCode(), ex.getMessage());
            return false;
        }
    }

    private boolean matches(Node node, Map<String, Object> attrs) {
        if (node instanceof PredicateNode predicate) {
            return evaluatePredicate(predicate, attrs);
        }
        if (node instanceof ConditionNode condition) {
            if (condition.all() != null) {
                for (Node child : condition.all()) {
                    if (!matches(child, attrs)) {
                        return false;
                    }
                }
            }
            if (condition.any() != null) {
                boolean anyMatched = false;
                for (Node child : condition.any()) {
                    if (matches(child, attrs)) {
                        anyMatched = true;
                        break;
                    }
                }
                if (!anyMatched) {
                    return false;
                }
            }
            if (condition.none() != null) {
                for (Node child : condition.none()) {
                    if (matches(child, attrs)) {
                        return false;
                    }
                }
            }
            return true;
        }
        return false;
    }

    private boolean evaluatePredicate(PredicateNode predicate, Map<String, Object> attrs) {
        String attr = predicate.attr();
        Object actual = attrs.get(attr);
        boolean present = attrs.containsKey(attr) && actual != null;
        if ("EXISTS".equals(predicate.op())) {
            boolean expectedPresent = !(predicate.value() instanceof Boolean flag) || flag;
            return expectedPresent == present;
        }
        if (!present) {
            LOG.warn("ABAC attribute missing, predicate evaluates false: attr={}, op={}", attr, predicate.op());
            return false;
        }
        Object expected = predicate.value();
        return switch (predicate.op()) {
            case "EQ" -> valuesEqual(actual, expected);
            case "NE" -> !valuesEqual(actual, expected);
            case "GT" -> {
                Integer cmp = compareValues(actual, expected);
                yield cmp != null && cmp > 0;
            }
            case "GTE" -> {
                Integer cmp = compareValues(actual, expected);
                yield cmp != null && cmp >= 0;
            }
            case "LT" -> {
                Integer cmp = compareValues(actual, expected);
                yield cmp != null && cmp < 0;
            }
            case "LTE" -> {
                Integer cmp = compareValues(actual, expected);
                yield cmp != null && cmp <= 0;
            }
            case "IN" -> inValues(actual, expected);
            case "NOT_IN" -> !inValues(actual, expected);
            case "BETWEEN" -> inRange(actual, expected);
            case "CONTAINS" -> containsValue(actual, expected);
            case "STARTS_WITH" -> String.valueOf(actual).startsWith(String.valueOf(expected));
            case "ENDS_WITH" -> String.valueOf(actual).endsWith(String.valueOf(expected));
            case "IN_CIDR" -> inCidr(actual, expected);
            default -> false;
        };
    }

    private boolean inRange(Object actual, Object expected) {
        if (!(expected instanceof List<?> list) || list.size() != 2) {
            return false;
        }
        Integer low = compareValues(actual, list.get(0));
        Integer high = compareValues(actual, list.get(1));
        return low != null && high != null && low >= 0 && high <= 0;
    }

    private boolean inValues(Object actual, Object expected) {
        if (!(expected instanceof List<?> list)) {
            return false;
        }
        for (Object item : list) {
            if (valuesEqual(actual, item)) {
                return true;
            }
        }
        return false;
    }

    private boolean containsValue(Object actual, Object expected) {
        if (actual instanceof String text) {
            return text.contains(String.valueOf(expected));
        }
        if (actual instanceof Collection<?> collection) {
            for (Object item : collection) {
                if (valuesEqual(item, expected)) {
                    return true;
                }
            }
            return false;
        }
        if (actual instanceof Map<?, ?> map) {
            return map.containsKey(String.valueOf(expected));
        }
        return String.valueOf(actual).contains(String.valueOf(expected));
    }

    private boolean inCidr(Object actual, Object expected) {
        List<?> cidrs;
        if (expected instanceof List<?> list) {
            cidrs = list;
        } else {
            cidrs = List.of(expected);
        }
        String ip = String.valueOf(actual);
        for (Object item : cidrs) {
            if (item instanceof String cidr && ipInCidr(ip, cidr)) {
                return true;
            }
        }
        return false;
    }

    private static boolean valuesEqual(Object actual, Object expected) {
        if (actual == expected) {
            return true;
        }
        if (actual == null || expected == null) {
            return false;
        }
        if (actual instanceof Number a && expected instanceof Number b) {
            BigDecimal left = decimal(a);
            BigDecimal right = decimal(b);
            if (left != null && right != null) {
                return left.compareTo(right) == 0;
            }
        }
        if (actual instanceof Boolean || expected instanceof Boolean) {
            return String.valueOf(actual).equalsIgnoreCase(String.valueOf(expected));
        }
        if (actual instanceof String || expected instanceof String) {
            return String.valueOf(actual).equals(String.valueOf(expected));
        }
        return actual.equals(expected);
    }

    private static Integer compareValues(Object actual, Object expected) {
        if (actual == null || expected == null) {
            return null;
        }
        if (actual instanceof Number a && expected instanceof Number b) {
            BigDecimal left = decimal(a);
            BigDecimal right = decimal(b);
            return left == null || right == null ? null : left.compareTo(right);
        }
        if (actual instanceof String a && expected instanceof String b) {
            return a.compareTo(b);
        }
        if (actual instanceof Comparable<?> && actual.getClass().isInstance(expected)) {
            @SuppressWarnings("unchecked")
            Comparable<Object> comparable = (Comparable<Object>) actual;
            return comparable.compareTo(expected);
        }
        return null;
    }

    private static BigDecimal decimal(Number value) {
        if (value instanceof BigDecimal decimal) {
            return decimal;
        }
        try {
            return new BigDecimal(value.toString());
        } catch (NumberFormatException ex) {
            return null;
        }
    }

    private static boolean ipInCidr(String ip, String cidr) {
        Cidr parsed = parseCidr(cidr);
        byte[] address = parseIp(ip);
        if (parsed == null || address == null || address.length != parsed.network().length) {
            return false;
        }
        int fullBytes = parsed.prefix() / 8;
        int remaining = parsed.prefix() % 8;
        for (int i = 0; i < fullBytes; i++) {
            if (address[i] != parsed.network()[i]) {
                return false;
            }
        }
        if (remaining > 0) {
            int mask = 0xFF << (8 - remaining);
            if ((address[fullBytes] & mask) != (parsed.network()[fullBytes] & mask)) {
                return false;
            }
        }
        return true;
    }

    private static Cidr parseCidr(String cidr) {
        if (cidr == null || cidr.isBlank()) {
            return null;
        }
        String text = cidr.trim();
        int slash = text.indexOf('/');
        if (slash >= 0 && slash != text.lastIndexOf('/')) {
            return null;
        }
        String ipPart = slash >= 0 ? text.substring(0, slash) : text;
        byte[] network = parseIp(ipPart);
        if (network == null) {
            return null;
        }
        int maxBits = network.length * 8;
        int prefix = maxBits;
        if (slash >= 0) {
            try {
                prefix = Integer.parseInt(text.substring(slash + 1));
            } catch (NumberFormatException ex) {
                return null;
            }
        }
        if (prefix < 0 || prefix > maxBits) {
            return null;
        }
        return new Cidr(network, prefix);
    }

    private static byte[] parseIp(String ip) {
        if (ip == null) {
            return null;
        }
        String text = ip.trim();
        boolean v4 = IPV4.matcher(text).matches();
        boolean v6 = text.indexOf(':') >= 0 && IPV6.matcher(text).matches();
        if (!v4 && !v6) {
            return null;
        }
        if (v4) {
            for (String part : text.split("\\.")) {
                try {
                    int value = Integer.parseInt(part);
                    if (value < 0 || value > 255) {
                        return null;
                    }
                } catch (NumberFormatException ex) {
                    return null;
                }
            }
        }
        try {
            return InetAddress.getByName(text).getAddress();
        } catch (UnknownHostException ex) {
            return null;
        }
    }

    private static String firstNonBlank(String first, String second) {
        if (first != null && !first.isBlank()) {
            return first;
        }
        if (second != null && !second.isBlank()) {
            return second;
        }
        return null;
    }

    private static String normalizeRequired(String incoming, String existing, String message) {
        String value = incoming != null && !incoming.isBlank() ? incoming : existing;
        if (value == null || value.isBlank()) {
            throw invalid(message);
        }
        return value.trim();
    }

    private Long currentUserId() {
        return TenantContextHolder.get() == null ? null : TenantContextHolder.get().userId();
    }

    private static BusinessException invalid(String message) {
        return new BusinessException(IamErrorCode.AUTHZ_CONFIG_INVALID, message);
    }

    private sealed interface Node permits ConditionNode, PredicateNode {
    }

    private record ConditionNode(List<Node> all, List<Node> any, List<Node> none) implements Node {
    }

    private record PredicateNode(String attr, String op, Object value) implements Node {
    }

    private record Cidr(byte[] network, int prefix) {
    }
}
