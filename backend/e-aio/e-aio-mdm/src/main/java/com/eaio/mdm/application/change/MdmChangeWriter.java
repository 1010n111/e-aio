package com.eaio.mdm.application.change;

import java.time.Instant;
import java.util.LinkedHashMap;
import java.util.Map;

import com.baomidou.mybatisplus.core.conditions.update.LambdaUpdateWrapper;
import com.eaio.approval.api.ApprovalApi;
import com.eaio.approval.api.dto.ApprovalSubmitCmd;
import com.eaio.common.exception.BusinessException;
import com.eaio.common.id.IdGenerator;
import com.eaio.common.json.JsonUtils;
import com.eaio.iam.api.dto.TenantContext;
import com.eaio.mdm.api.MdChangeStatus;
import com.eaio.mdm.api.MdChangeType;
import com.eaio.mdm.api.MdmErrorCode;
import com.eaio.mdm.domain.instance.MdChange;
import com.eaio.mdm.domain.instance.MdInstance;
import com.eaio.mdm.infrastructure.persistence.mapper.MdChangeMapper;
import org.springframework.boot.autoconfigure.condition.ConditionalOnProperty;
import org.springframework.stereotype.Service;

@Service
@ConditionalOnProperty(name = "spring.datasource.url")
public class MdmChangeWriter {

    private final MdChangeMapper changeMapper;
    private final IdGenerator idGenerator;
    private final ApprovalApi approvalApi;

    public MdmChangeWriter(MdChangeMapper changeMapper, IdGenerator idGenerator, ApprovalApi approvalApi) {
        this.changeMapper = changeMapper;
        this.idGenerator = idGenerator;
        this.approvalApi = approvalApi;
    }

    public MdChange submit(MdInstance instance, MdChangeType changeType, Map<String, Object> before,
            Map<String, Object> after, Integer version, String reason, TenantContext ctx) {
        long changeId = idGenerator.nextId();
        Instant now = Instant.now();
        MdChange change = new MdChange();
        change.setId(changeId);
        change.setTypeId(instance.getTypeId());
        change.setTypeCode(instance.getTypeCode());
        change.setInstanceId(instance.getId());
        change.setChangeType(changeType.name());
        change.setBeforeJson(before == null ? null : JsonUtils.toJson(before));
        change.setAfterJson(JsonUtils.toJson(after));
        change.setReason(reason);
        change.setStatus(MdChangeStatus.PENDING.name());
        change.setApplicantId(ctx.userId());
        change.setOrgId(instance.getOrgId());
        change.setVersion(version);
        change.setCreatedAt(now);
        change.setCreatedBy(ctx.userId());
        change.setUpdatedAt(now);
        change.setUpdatedBy(ctx.userId());
        changeMapper.insert(change);
        long approvalId;
        try {
            approvalId = approvalApi.submit(buildCmd(change, instance));
        } catch (RuntimeException e) {
            throw new BusinessException(MdmErrorCode.MDM_APPROVAL_UNAVAILABLE);
        }
        changeMapper.update(null, new LambdaUpdateWrapper<MdChange>()
                .eq(MdChange::getId, changeId)
                .set(MdChange::getApprovalInstanceId, approvalId));
        change.setApprovalInstanceId(approvalId);
        return change;
    }

    private ApprovalSubmitCmd buildCmd(MdChange change, MdInstance instance) {
        Map<String, Object> summary = new LinkedHashMap<>();
        summary.put("typeCode", instance.getTypeCode());
        summary.put("changeType", change.getChangeType());
        summary.put("instanceId", instance.getId());
        Map<String, Object> variables = new LinkedHashMap<>();
        variables.put("mdmTypeCode", instance.getTypeCode());
        variables.put("mdmChangeType", change.getChangeType());
        variables.put("mdmInstanceId", instance.getId());
        return new ApprovalSubmitCmd("mdm.change", String.valueOf(change.getId()),
                "主数据变更-" + instance.getTypeCode() + "-" + instance.getCode(), summary,
                "/mdm/change/" + change.getId(), null, null, variables, null);
    }
}
