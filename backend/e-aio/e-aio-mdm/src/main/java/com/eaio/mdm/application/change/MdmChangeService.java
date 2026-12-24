package com.eaio.mdm.application.change;

import java.time.Instant;
import java.util.HashMap;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Objects;
import java.util.UUID;

import com.baomidou.mybatisplus.core.conditions.query.LambdaQueryWrapper;
import com.baomidou.mybatisplus.extension.plugins.pagination.Page;
import com.eaio.approval.api.ApprovalApi;
import com.eaio.approval.api.events.ApprovalCompletedEvent;
import com.eaio.audit.api.AuditAction;
import com.eaio.audit.api.AuditApi;
import com.eaio.audit.api.AuditLog;
import com.eaio.audit.api.AuditMode;
import com.eaio.audit.api.AuditResult;
import com.eaio.audit.api.AuditSource;
import com.eaio.audit.api.dto.AuditEventCmd;
import com.eaio.common.api.PageResult;
import com.eaio.common.exception.BusinessException;
import com.eaio.common.json.JsonUtils;
import com.eaio.iam.api.OrgApi;
import com.eaio.iam.api.TenantCtxProvider;
import com.eaio.iam.api.dto.TenantContext;
import com.eaio.mdm.api.MdChangeStatus;
import com.eaio.mdm.api.MdChangeType;
import com.eaio.mdm.api.MdmErrorCode;
import com.eaio.mdm.api.dto.MasterDataChangeDTO;
import com.eaio.mdm.api.dto.MasterDataChangeQuery;
import com.eaio.mdm.application.instance.MdmInstanceService;
import com.eaio.mdm.application.instance.MdmInstanceValidator;
import com.eaio.mdm.application.instance.MdmQueryRules;
import com.eaio.mdm.domain.config.MdAttribute;
import com.eaio.mdm.domain.instance.MdChange;
import com.eaio.mdm.infrastructure.persistence.mapper.MdAttributeMapper;
import com.eaio.mdm.infrastructure.persistence.mapper.MdChangeMapper;
import org.springframework.boot.autoconfigure.condition.ConditionalOnProperty;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Propagation;
import org.springframework.transaction.annotation.Transactional;

@Service
@ConditionalOnProperty(name = "spring.datasource.url")
public class MdmChangeService {

    private static final String BIZ_TYPE = "mdm.change";

    private final MdChangeMapper changeMapper;
    private final MdAttributeMapper attributeMapper;
    private final MdmInstanceService instanceService;
    private final ApprovalApi approvalApi;
    private final TenantCtxProvider tenantCtxProvider;
    private final OrgApi orgApi;
    private final AuditApi auditApi;

    public MdmChangeService(MdChangeMapper changeMapper, MdAttributeMapper attributeMapper,
            MdmInstanceService instanceService, ApprovalApi approvalApi, TenantCtxProvider tenantCtxProvider,
            OrgApi orgApi, AuditApi auditApi) {
        this.changeMapper = changeMapper;
        this.attributeMapper = attributeMapper;
        this.instanceService = instanceService;
        this.approvalApi = approvalApi;
        this.tenantCtxProvider = tenantCtxProvider;
        this.orgApi = orgApi;
        this.auditApi = auditApi;
    }

    @Transactional(readOnly = true)
    public PageResult<MasterDataChangeDTO> getPage(MasterDataChangeQuery query) {
        int pageNum = query == null || query.pageNum() <= 0 ? 1 : query.pageNum();
        int pageSize = MdmQueryRules.pageSize(query == null ? null : query.pageSize());
        LambdaQueryWrapper<MdChange> wrapper = new LambdaQueryWrapper<>();
        if (query != null) {
            if (query.typeCode() != null && !query.typeCode().isBlank()) {
                wrapper.eq(MdChange::getTypeCode, query.typeCode().trim());
            }
            if (query.instanceId() != null) {
                wrapper.eq(MdChange::getInstanceId, query.instanceId());
            }
            if (query.status() != null) {
                wrapper.eq(MdChange::getStatus, query.status().name());
            }
        }
        applyVisibility(wrapper, tenantCtxProvider.currentOrgId().orElse(null));
        wrapper.orderByDesc(MdChange::getCreatedAt).orderByDesc(MdChange::getId);
        Page<MdChange> page = changeMapper.selectPage(new Page<>(pageNum, pageSize), wrapper);
        Map<Long, List<MdAttribute>> cache = new HashMap<>();
        return PageResult.from(pageNum, pageSize, page.getTotal(),
                page.getRecords().stream().map(change -> toDto(change, cache)).toList());
    }

    @Transactional(readOnly = true)
    public MasterDataChangeDTO get(long id) {
        MdChange change = requireChange(id);
        return toDto(change, new HashMap<>());
    }

    @Transactional(rollbackFor = Exception.class)
    @AuditLog(module = "mdm", action = AuditAction.UPDATE, mode = AuditMode.ASYNC,
            objectType = "mdm_change", objectId = "#p0.toString()", captureBefore = true,
            captureAfter = true, summary = "撤回主数据变更申请")
    public MasterDataChangeDTO withdraw(long id, String reason) {
        MdChange change = requireChange(id);
        TenantContext ctx = tenantCtxProvider.require();
        if (!Objects.equals(change.getApplicantId(), ctx.userId())) {
            throw new BusinessException(MdmErrorCode.MDM_CHANGE_NOT_WITHDRAWABLE);
        }
        if (!MdChangeStatus.PENDING.name().equals(change.getStatus())) {
            throw new BusinessException(MdmErrorCode.MDM_CHANGE_STATUS_INVALID);
        }
        if (change.getApprovalInstanceId() == null) {
            throw new BusinessException(MdmErrorCode.MDM_CHANGE_APPROVAL_MISSING);
        }
        try {
            approvalApi.withdraw(change.getApprovalInstanceId(), reason);
        } catch (RuntimeException e) {
            throw new BusinessException(MdmErrorCode.MDM_APPROVAL_UNAVAILABLE);
        }
        return toDto(change, new HashMap<>());
    }

    @Transactional(propagation = Propagation.MANDATORY, rollbackFor = Exception.class)
    public void handleApprovalCompleted(ApprovalCompletedEvent event) {
        if (event == null || !BIZ_TYPE.equals(event.bizType()) || event.instanceId() == null) {
            return;
        }
        MdChange change = changeMapper.selectOne(new LambdaQueryWrapper<MdChange>()
                .eq(MdChange::getApprovalInstanceId, event.instanceId()).last("FOR UPDATE"));
        if (change == null || !MdChangeStatus.PENDING.name().equals(change.getStatus())) {
            return;
        }
        long operatorId = event.operatorId() != null ? event.operatorId() : change.getApplicantId();
        Instant now = Instant.now();
        String result = event.result() == null ? "" : event.result();
        switch (result) {
            case "APPROVED" -> applyApproved(change, operatorId, now);
            case "REJECTED", "TERMINATED" -> settleRejected(change, operatorId, now, result);
            case "WITHDRAWN" -> settleWithdrawn(change, operatorId, now);
            default -> {
            }
        }
    }

    private void applyApproved(MdChange change, long operatorId, Instant now) {
        try {
            if (MdChangeType.CREATE.name().equals(change.getChangeType())) {
                instanceService.applyCreateChange(change, operatorId, now);
            } else if (MdChangeType.UPDATE.name().equals(change.getChangeType())) {
                instanceService.applyUpdateChange(change, operatorId, now);
            } else if (MdChangeType.MERGE.name().equals(change.getChangeType())) {
                instanceService.applyMergeChange(change, operatorId, now);
            } else {
                throw new BusinessException(MdmErrorCode.MDM_CHANGE_APPLY_FAILED);
            }
        } catch (BusinessException e) {
            updateStatus(change, MdChangeStatus.FAILED, null, operatorId, now);
            recordAudit(change, AuditAction.APPROVE, AuditResult.FAILURE, operatorId, "APPROVED",
                    "主数据变更应用失败", now);
            return;
        }
        updateStatus(change, MdChangeStatus.APPLIED, now, operatorId, now);
        recordAudit(change, AuditAction.APPROVE, AuditResult.SUCCESS, operatorId, "APPROVED",
                "审批通过，应用主数据变更", now);
    }

    private void settleRejected(MdChange change, long operatorId, Instant now, String result) {
        if (MdChangeType.CREATE.name().equals(change.getChangeType())) {
            instanceService.revertCreateChange(change, operatorId);
        }
        updateStatus(change, MdChangeStatus.REJECTED, null, operatorId, now);
        recordAudit(change, AuditAction.REJECT, AuditResult.SUCCESS, operatorId, result,
                "审批驳回，回退变更申请", now);
    }

    private void settleWithdrawn(MdChange change, long operatorId, Instant now) {
        if (MdChangeType.CREATE.name().equals(change.getChangeType())) {
            instanceService.revertCreateChange(change, operatorId);
        }
        updateStatus(change, MdChangeStatus.WITHDRAWN, null, operatorId, now);
        recordAudit(change, AuditAction.UPDATE, AuditResult.SUCCESS, operatorId, "WITHDRAWN",
                "撤回主数据变更申请", now);
    }

    private void updateStatus(MdChange change, MdChangeStatus status, Instant appliedAt, long operatorId,
            Instant now) {
        change.setStatus(status.name());
        change.setAppliedAt(appliedAt);
        change.setUpdatedAt(now);
        change.setUpdatedBy(operatorId);
        changeMapper.updateById(change);
    }

    private void recordAudit(MdChange change, AuditAction action, AuditResult result, long operatorId,
            String approvalResult, String summary, Instant now) {
        Map<String, Object> before = new LinkedHashMap<>();
        before.put("status", MdChangeStatus.PENDING.name());
        Map<String, Object> after = new LinkedHashMap<>();
        after.put("status", change.getStatus());
        after.put("result", approvalResult);
        AuditEventCmd cmd = new AuditEventCmd(UUID.randomUUID(), "mdm_change:" + change.getId(), now, operatorId,
                null, change.getOrgId(), "mdm", action, "mdm_change", String.valueOf(change.getId()), summary,
                before, after, result,
                result == AuditResult.FAILURE ? MdmErrorCode.MDM_CHANGE_APPLY_FAILED.getCode() : null,
                null, null, null, null, null, null, AuditSource.ASYNC);
        auditApi.record(cmd);
    }

    private MdChange requireChange(long id) {
        MdChange change = changeMapper.selectById(id);
        if (change == null || !visible(change, tenantCtxProvider.currentOrgId().orElse(null))) {
            throw new BusinessException(MdmErrorCode.MDM_CHANGE_NOT_FOUND);
        }
        return change;
    }

    private boolean visible(MdChange change, Long curOrgId) {
        if (curOrgId == null || change.getOrgId() == null) {
            return true;
        }
        return subtreeIds(curOrgId).contains(change.getOrgId());
    }

    private void applyVisibility(LambdaQueryWrapper<MdChange> wrapper, Long orgId) {
        if (orgId == null) {
            return;
        }
        List<Long> subtreeIds = subtreeIds(orgId);
        wrapper.and(w -> {
            w.isNull(MdChange::getOrgId);
            if (subtreeIds != null && !subtreeIds.isEmpty()) {
                w.or(o -> o.in(MdChange::getOrgId, subtreeIds));
            }
        });
    }

    private List<Long> subtreeIds(Long orgId) {
        try {
            List<Long> ids = orgApi.subtreeIds(orgId);
            return ids == null ? List.of() : ids;
        } catch (RuntimeException e) {
            throw new BusinessException(MdmErrorCode.MDM_IAM_UNAVAILABLE);
        }
    }

    private MasterDataChangeDTO toDto(MdChange change, Map<Long, List<MdAttribute>> cache) {
        List<MdAttribute> definitions = cache.computeIfAbsent(change.getTypeId(),
                typeId -> attributeMapper.selectList(new LambdaQueryWrapper<MdAttribute>()
                        .eq(MdAttribute::getTypeId, typeId)
                        .orderByAsc(MdAttribute::getSortOrder).orderByAsc(MdAttribute::getId)));
        return new MasterDataChangeDTO(change.getId(), change.getInstanceId(), change.getTypeCode(),
                MdChangeType.valueOf(change.getChangeType()), MdChangeStatus.valueOf(change.getStatus()),
                change.getReason(), change.getApprovalInstanceId(), change.getApplicantId(), change.getOrgId(),
                change.getAppliedAt(), change.getVersion(), change.getCreatedAt(),
                parseSnapshot(change.getBeforeJson(), definitions),
                parseSnapshot(change.getAfterJson(), definitions));
    }

    private Map<String, Object> parseSnapshot(String json, List<MdAttribute> definitions) {
        if (json == null || json.isBlank()) {
            return null;
        }
        Map<String, Object> snapshot = new LinkedHashMap<>(JsonUtils.toMap(json));
        Object attrs = snapshot.get("attrs");
        if (attrs instanceof Map<?, ?> attrMap) {
            Map<String, Object> converted = new LinkedHashMap<>();
            for (Map.Entry<?, ?> entry : attrMap.entrySet()) {
                converted.put(String.valueOf(entry.getKey()), entry.getValue());
            }
            snapshot.put("attrs", MdmInstanceValidator.mask(converted, definitions));
        }
        return snapshot;
    }
}
