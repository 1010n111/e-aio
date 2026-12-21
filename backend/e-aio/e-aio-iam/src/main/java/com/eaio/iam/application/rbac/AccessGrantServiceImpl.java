package com.eaio.iam.application.rbac;

import com.baomidou.mybatisplus.core.conditions.query.LambdaQueryWrapper;
import com.baomidou.mybatisplus.core.conditions.update.LambdaUpdateWrapper;
import com.eaio.common.exception.BusinessException;
import com.eaio.common.id.IdGenerator;
import com.eaio.iam.api.AccessGrantApi;
import com.eaio.iam.api.IamErrorCode;
import com.eaio.iam.api.dto.AccessGrantCmd;
import com.eaio.iam.application.context.TenantContextHolder;
import com.eaio.iam.infrastructure.persistence.entity.AccessGrant;
import com.eaio.iam.infrastructure.persistence.mapper.AccessGrantMapper;
import org.springframework.boot.autoconfigure.condition.ConditionalOnProperty;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.time.Instant;
import java.util.Set;
import java.util.stream.Collectors;

@Service
@ConditionalOnProperty(name = "spring.datasource.url")
public class AccessGrantServiceImpl implements AccessGrantApi {

    private static final Set<String> GRANT_TYPES = Set.of("APPROVAL_CROSS_ORG", "TEMP_DATA_SCOPE", "DELEGATION");

    private final AccessGrantMapper accessGrantMapper;
    private final IdGenerator idGenerator;

    public AccessGrantServiceImpl(AccessGrantMapper accessGrantMapper, IdGenerator idGenerator) {
        this.accessGrantMapper = accessGrantMapper;
        this.idGenerator = idGenerator;
    }

    @Override
    @Transactional
    public long grant(AccessGrantCmd cmd) {
        validate(cmd);
        Instant now = Instant.now();
        String businessId = normalize(cmd.businessId());
        Instant validFrom = cmd.validFrom() == null ? now : cmd.validFrom();
        Instant validTo = cmd.validTo();
        Long operator = currentUserId();
        Long grantedBy = operator == null ? 0L : operator;
        String orgIds = cmd.orgIds() == null || cmd.orgIds().isEmpty() ? null
                : cmd.orgIds().stream().map(String::valueOf).collect(Collectors.joining(","));

        LambdaQueryWrapper<AccessGrant> wrapper = new LambdaQueryWrapper<AccessGrant>()
                .eq(AccessGrant::getGranteeUserId, cmd.granteeUserId())
                .eq(AccessGrant::getGrantType, cmd.grantType())
                .eq(AccessGrant::getResourceCode, cmd.resourceCode())
                .eq(AccessGrant::getStatus, "ACTIVE")
                .eq(AccessGrant::getDeleted, false);
        if (businessId == null) {
            wrapper.isNull(AccessGrant::getBusinessId);
        } else {
            wrapper.eq(AccessGrant::getBusinessId, businessId);
        }
        AccessGrant existing = accessGrantMapper.selectOne(wrapper.last("LIMIT 1"));
        if (existing != null) {
            existing.setOrgIds(orgIds);
            existing.setValidFrom(validFrom);
            existing.setValidTo(validTo);
            existing.setUpdatedAt(now);
            existing.setUpdatedBy(operator);
            existing.setVersion(existing.getVersion() == null ? 1 : existing.getVersion() + 1);
            accessGrantMapper.updateById(existing);
            return existing.getId();
        }
        AccessGrant grant = new AccessGrant();
        grant.setId(idGenerator.nextId());
        grant.setGranteeUserId(cmd.granteeUserId());
        grant.setGrantType(cmd.grantType());
        grant.setResourceCode(cmd.resourceCode());
        grant.setBusinessId(businessId);
        grant.setOrgIds(orgIds);
        grant.setValidFrom(validFrom);
        grant.setValidTo(validTo);
        grant.setGrantedBy(grantedBy);
        grant.setStatus("ACTIVE");
        grant.setCreatedAt(now);
        grant.setCreatedBy(operator);
        grant.setVersion(0);
        grant.setDeleted(false);
        accessGrantMapper.insert(grant);
        return grant.getId();
    }

    @Override
    @Transactional
    public int revoke(String resourceCode, String businessId) {
        if (resourceCode == null || resourceCode.isBlank()) {
            throw new BusinessException(IamErrorCode.ACCESS_GRANT_INVALID);
        }
        String normalized = normalize(businessId);
        LambdaUpdateWrapper<AccessGrant> wrapper = new LambdaUpdateWrapper<AccessGrant>()
                .eq(AccessGrant::getResourceCode, resourceCode)
                .eq(AccessGrant::getStatus, "ACTIVE")
                .eq(AccessGrant::getDeleted, false)
                .set(AccessGrant::getStatus, "REVOKED")
                .set(AccessGrant::getUpdatedAt, Instant.now())
                .set(AccessGrant::getUpdatedBy, currentUserId());
        if (normalized == null) {
            wrapper.isNull(AccessGrant::getBusinessId);
        } else {
            wrapper.eq(AccessGrant::getBusinessId, normalized);
        }
        return accessGrantMapper.update(null, wrapper);
    }

    private static void validate(AccessGrantCmd cmd) {
        if (cmd == null || cmd.grantType() == null || !GRANT_TYPES.contains(cmd.grantType())
                || cmd.granteeUserId() <= 0
                || cmd.resourceCode() == null || cmd.resourceCode().isBlank()
                || cmd.validTo() == null) {
            throw new BusinessException(IamErrorCode.ACCESS_GRANT_INVALID);
        }
        String businessId = normalize(cmd.businessId());
        if (businessId == null && !"TEMP_DATA_SCOPE".equals(cmd.grantType())) {
            throw new BusinessException(IamErrorCode.ACCESS_GRANT_INVALID, "businessId 必填");
        }
        Instant now = Instant.now();
        Instant validFrom = cmd.validFrom() == null ? now : cmd.validFrom();
        if (!cmd.validTo().isAfter(validFrom) || !cmd.validTo().isAfter(now)) {
            throw new BusinessException(IamErrorCode.ACCESS_GRANT_INVALID, "有效期无效");
        }
        if (cmd.orgIds() != null && cmd.orgIds().stream().anyMatch(id -> id == null || id <= 0)) {
            throw new BusinessException(IamErrorCode.ACCESS_GRANT_INVALID, "orgIds 非法");
        }
    }

    private static String normalize(String value) {
        if (value == null) {
            return null;
        }
        String trimmed = value.trim();
        return trimmed.isEmpty() ? null : trimmed;
    }

    private static Long currentUserId() {
        return TenantContextHolder.get() == null ? null : TenantContextHolder.get().userId();
    }
}
