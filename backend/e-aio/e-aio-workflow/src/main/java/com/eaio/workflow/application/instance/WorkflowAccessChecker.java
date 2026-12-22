package com.eaio.workflow.application.instance;

import java.util.List;

import com.baomidou.mybatisplus.core.conditions.query.LambdaQueryWrapper;
import com.eaio.common.api.ErrorCode;
import com.eaio.common.exception.BusinessException;
import com.eaio.iam.api.OrgApi;
import com.eaio.iam.api.dto.TenantContext;
import com.eaio.workflow.api.WorkflowErrorCode;
import com.eaio.workflow.domain.instance.ProcessInstance;
import com.eaio.workflow.domain.instance.ProcessTask;
import com.eaio.workflow.infrastructure.persistence.mapper.ProcessTaskMapper;
import org.springframework.beans.factory.ObjectProvider;
import org.springframework.boot.autoconfigure.condition.ConditionalOnProperty;
import org.springframework.security.core.Authentication;
import org.springframework.security.core.context.SecurityContextHolder;
import org.springframework.stereotype.Component;

@Component
@ConditionalOnProperty(name = "spring.datasource.url")
public class WorkflowAccessChecker {

    private final ProcessTaskMapper taskMapper;
    private final ObjectProvider<OrgApi> orgApiProvider;

    public WorkflowAccessChecker(ProcessTaskMapper taskMapper, ObjectProvider<OrgApi> orgApiProvider) {
        this.taskMapper = taskMapper;
        this.orgApiProvider = orgApiProvider;
    }

    public boolean hasAuthority(String code) {
        Authentication authentication = SecurityContextHolder.getContext().getAuthentication();
        if (authentication == null || authentication.getAuthorities() == null) {
            return false;
        }
        return authentication.getAuthorities().stream()
                .anyMatch(authority -> code.equals(authority.getAuthority()));
    }

    public boolean hasInstanceAllAuthority() {
        return hasAuthority("workflow:instance:all") || hasAuthority("approval:instance:all");
    }

    public boolean hasTaskAllAuthority() {
        return hasAuthority("workflow:task:all") || hasAuthority("approval:task:all");
    }

    public boolean isParticipant(ProcessInstance instance, TenantContext ctx) {
        if (instance == null || ctx == null) {
            return false;
        }
        if (Long.valueOf(ctx.userId()).equals(instance.getInitiatorId())) {
            return true;
        }
        Long count = taskMapper.selectCount(new LambdaQueryWrapper<ProcessTask>()
                .eq(ProcessTask::getInstanceId, instance.getId())
                .eq(ProcessTask::getAssigneeId, ctx.userId()));
        return count != null && count > 0;
    }

    public boolean orgInSubtree(Long orgId, TenantContext ctx) {
        if (ctx.superAdmin()) {
            return true;
        }
        if (ctx.orgId() == null || orgId == null) {
            return false;
        }
        OrgApi orgApi = orgApiProvider.getIfAvailable();
        if (orgApi == null) {
            return orgId.equals(ctx.orgId());
        }
        List<Long> subtree = orgApi.subtreeIds(ctx.orgId());
        return subtree != null && subtree.contains(orgId);
    }

    public List<Long> currentOrgSubtree(TenantContext ctx) {
        if (ctx == null || ctx.orgId() == null) {
            return List.of();
        }
        OrgApi orgApi = orgApiProvider.getIfAvailable();
        if (orgApi == null) {
            return List.of(ctx.orgId());
        }
        List<Long> subtree = orgApi.subtreeIds(ctx.orgId());
        return subtree == null ? List.of() : subtree;
    }

    public void requireInstanceVisible(ProcessInstance instance, TenantContext ctx, boolean allPermitted) {
        if (ctx.superAdmin() || isParticipant(instance, ctx)) {
            return;
        }
        if (allPermitted && orgInSubtree(instance.getOrgId(), ctx)) {
            return;
        }
        throw new BusinessException(ErrorCode.FORBIDDEN, "无权查看该流程实例: " + instance.getId());
    }

    public void requireTaskVisible(ProcessTask task, ProcessInstance instance, TenantContext ctx) {
        if (ctx.superAdmin()) {
            return;
        }
        if (Long.valueOf(ctx.userId()).equals(task.getAssigneeId())) {
            return;
        }
        if (instance != null && isParticipant(instance, ctx)) {
            return;
        }
        if (instance != null && hasTaskAllAuthority()
                && orgInSubtree(instance.getOrgId(), ctx)) {
            return;
        }
        throw new BusinessException(ErrorCode.FORBIDDEN, "无权查看该任务: " + task.getId());
    }

    public void requireInstanceExists(ProcessInstance instance, long instanceId) {
        if (instance == null) {
            throw new BusinessException(WorkflowErrorCode.WF_INSTANCE_NOT_FOUND, "流程实例不存在: " + instanceId);
        }
    }
}
