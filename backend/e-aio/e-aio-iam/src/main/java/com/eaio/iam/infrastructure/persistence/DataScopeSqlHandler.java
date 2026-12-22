package com.eaio.iam.infrastructure.persistence;

import com.baomidou.mybatisplus.core.conditions.query.LambdaQueryWrapper;
import com.baomidou.mybatisplus.extension.plugins.handler.MultiDataPermissionHandler;
import com.eaio.iam.api.PermissionApi;
import com.eaio.iam.api.TenantCtxProvider;
import com.eaio.iam.api.IamErrorCode;
import com.eaio.iam.api.dto.DataScopeDTO;
import com.eaio.iam.api.dto.TenantContext;
import com.eaio.common.exception.BusinessException;
import com.eaio.iam.infrastructure.persistence.entity.DataScopeResource;
import com.eaio.iam.infrastructure.persistence.mapper.DataScopeResourceMapper;
import net.sf.jsqlparser.JSQLParserException;
import net.sf.jsqlparser.expression.Expression;
import net.sf.jsqlparser.parser.CCJSqlParserUtil;
import net.sf.jsqlparser.schema.Table;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.boot.autoconfigure.condition.ConditionalOnProperty;
import org.springframework.stereotype.Component;

import java.util.List;
import java.util.ArrayList;
import java.util.regex.Pattern;
import java.util.stream.Collectors;

@Component
@ConditionalOnProperty(name = "spring.datasource.url")
public class DataScopeSqlHandler implements MultiDataPermissionHandler {

    private static final Logger log = LoggerFactory.getLogger(DataScopeSqlHandler.class);
    private static final Pattern COLUMN = Pattern.compile("^[a-z][a-z0-9_]{0,62}$");

    private final TenantCtxProvider tenantCtxProvider;
    private final PermissionApi permissionApi;
    private final DataScopeResourceMapper resourceMapper;
    private final int maxInlineIds;
    private final int existsMaxIds;

    public DataScopeSqlHandler(TenantCtxProvider tenantCtxProvider, PermissionApi permissionApi,
                               DataScopeResourceMapper resourceMapper,
                               @Value("${eaio.iam.data-scope.max-inline-ids:2000}") int maxInlineIds,
                               @Value("${eaio.iam.data-scope.exists-max-ids:20000}") int existsMaxIds) {
        this.tenantCtxProvider = tenantCtxProvider;
        this.permissionApi = permissionApi;
        this.resourceMapper = resourceMapper;
        this.maxInlineIds = maxInlineIds;
        this.existsMaxIds = existsMaxIds;
    }

    @Override
    public Expression getSqlSegment(Table table, Expression where, String mappedStatementId) {
        if (mappedStatementId != null
                && (mappedStatementId.startsWith("com.eaio.iam.infrastructure.persistence.mapper.")
                || mappedStatementId.startsWith("com.eaio.audit.infrastructure.persistence.mapper."))) {
            return null;
        }
        String tableName = table.getName();
        DataScopeResource resource = resourceMapper.selectList(new LambdaQueryWrapper<DataScopeResource>()
                        .eq(DataScopeResource::getEnabled, true).eq(DataScopeResource::getDeleted, false)
                        .orderByAsc(DataScopeResource::getId)).stream()
                .filter(r -> tableName.equalsIgnoreCase(r.getTableName())).findFirst().orElse(null);
        if (resource == null) {
            return null;
        }
        TenantContext context = tenantCtxProvider.current().orElse(null);
        if (context == null || context.userId() <= 0 || context.orgId() == null) {
            throw new BusinessException(IamErrorCode.TENANT_CONTEXT_MISSING);
        }
        DataScopeDTO scope = permissionApi.resolveDataScope(context.userId(), resource.getResourceCode(), context.orgId());
        if (scope == null || (scope.scopeType() != null
                && ("EMPTY_NO_RULE".equals(scope.scopeType()) || "ALL".equals(scope.scopeType())))) {
            return null;
        }
        String alias = table.getAlias() != null && table.getAlias().getName() != null
                ? table.getAlias().getName() : tableName;
        if (scope.deny()) {
            return parse("1 = 0");
        }
        List<Long> orgIds = scope.orgIds() == null ? List.of() : scope.orgIds();
        Long ownerId = scope.ownerId();
        String orgColumn = column(resource.getOrgColumn());
        String ownerColumn = column(resource.getOwnerColumn());
        String orgCondition = null;
        if (!orgIds.isEmpty()) {
            if (orgColumn == null) {
                log.warn("数据权限资源缺少 org_column：resource={}", resource.getResourceCode());
                return parse("1 = 0");
            }
            if (orgIds.size() <= maxInlineIds) {
                String ids = orgIds.stream().map(String::valueOf).collect(Collectors.joining(","));
                orgCondition = alias + "." + orgColumn + " = ANY(ARRAY[" + ids + "])";
            } else if (orgIds.size() <= existsMaxIds) {
                String ids = orgIds.stream().map(String::valueOf).collect(Collectors.joining(","));
                log.debug("数据权限降级 EXISTS：resource={} orgIds={}", resource.getResourceCode(), orgIds.size());
                orgCondition = "EXISTS (SELECT 1 FROM eaio_iam.org_node_path p WHERE p.descendant_id = "
                        + alias + "." + orgColumn + " AND p.ancestor_id = ANY(ARRAY[" + ids + "]))";
            } else {
                log.error("数据权限组织范围超过上限，拒绝全部行：resource={} orgIds={}", resource.getResourceCode(),
                        orgIds.size());
                return parse("1 = 0");
            }
        }
        String ownerCondition = null;
        if (ownerId != null) {
            if (ownerColumn == null) {
                log.warn("数据权限资源缺少 owner_column：resource={}", resource.getResourceCode());
                return parse("1 = 0");
            }
            ownerCondition = alias + "." + ownerColumn + " = " + ownerId;
        }
        String businessCondition = null;
        List<String> businessIds = scope.businessIds() == null ? List.of() : scope.businessIds();
        List<Long> numericIds = new ArrayList<>();
        for (String businessId : businessIds) {
            try {
                numericIds.add(Long.parseLong(businessId.trim()));
            } catch (RuntimeException ex) {
                log.warn("businessId grant 非数字主键无法下推 SQL：resource={} businessId={}",
                        resource.getResourceCode(), businessId);
            }
        }
        if (!numericIds.isEmpty()) {
            String ids = numericIds.stream().map(String::valueOf).collect(Collectors.joining(","));
            businessCondition = alias + ".id = ANY(ARRAY[" + ids + "])";
        }
        List<String> conditions = new ArrayList<>();
        if (orgCondition != null) {
            conditions.add(orgCondition);
        }
        if (ownerCondition != null) {
            conditions.add(ownerCondition);
        }
        if (businessCondition != null) {
            conditions.add(businessCondition);
        }
        String condition = conditions.isEmpty() ? "1 = 0" : "(" + String.join(" OR ", conditions) + ")";
        return parse(condition);
    }

    private static String column(String value) {
        if (value == null || value.isBlank()) {
            return null;
        }
        String trimmed = value.trim().toLowerCase();
        if (!COLUMN.matcher(trimmed).matches()) {
            throw new IllegalStateException("数据权限列名非法：" + value);
        }
        return trimmed;
    }

    private static Expression parse(String condition) {
        try {
            return CCJSqlParserUtil.parseCondExpression(condition);
        } catch (JSQLParserException ex) {
            throw new IllegalStateException("数据权限 SQL 片段解析失败：" + condition, ex);
        }
    }
}
