package com.eaio.audit.application;

import com.eaio.audit.api.AuditResult;
import com.eaio.audit.api.AuditSource;
import com.eaio.audit.api.dto.AuditEventCmd;
import com.eaio.audit.config.AuditProperties;
import com.eaio.audit.domain.AuditHashFields;
import com.eaio.audit.domain.ChainHasher;
import com.eaio.audit.infrastructure.persistence.entity.AuditEventEntity;
import com.eaio.audit.infrastructure.persistence.entity.FinTrailEntity;
import com.eaio.audit.infrastructure.persistence.entity.LoginLogEntity;
import com.eaio.audit.infrastructure.persistence.entity.PermChangeEntity;
import com.eaio.audit.infrastructure.persistence.mapper.AuditEventMapper;
import com.eaio.audit.infrastructure.persistence.mapper.ChainLockMapper;
import com.eaio.audit.infrastructure.persistence.mapper.FinTrailMapper;
import com.eaio.audit.infrastructure.persistence.mapper.LoginLogMapper;
import com.eaio.audit.infrastructure.persistence.mapper.PermChangeMapper;
import com.eaio.common.json.JsonUtils;
import com.eaio.common.id.IdGenerator;
import java.time.Instant;
import java.time.temporal.ChronoUnit;
import java.util.List;
import java.util.Map;
import java.util.UUID;
import org.springframework.boot.autoconfigure.condition.ConditionalOnProperty;
import org.springframework.stereotype.Component;

@Component
@ConditionalOnProperty(name = "spring.datasource.url")
public class AuditChainWriter {
    private final AuditEventMapper eventMapper;
    private final LoginLogMapper loginMapper;
    private final PermChangeMapper permMapper;
    private final FinTrailMapper finMapper;
    private final ChainLockMapper lockMapper;
    private final AuditProperties props;
    private final IdGenerator idGenerator;
    private final ChainFreezeRegistry freezeRegistry;

    public AuditChainWriter(AuditEventMapper eventMapper, LoginLogMapper loginMapper,
            PermChangeMapper permMapper, FinTrailMapper finMapper, ChainLockMapper lockMapper,
            AuditProperties props, IdGenerator idGenerator, ChainFreezeRegistry freezeRegistry) {
        this.eventMapper = eventMapper;
        this.loginMapper = loginMapper;
        this.permMapper = permMapper;
        this.finMapper = finMapper;
        this.lockMapper = lockMapper;
        this.props = props;
        this.idGenerator = idGenerator;
        this.freezeRegistry = freezeRegistry;
    }

    public AuditEventEntity appendEvent(AuditEventCmd cmd) {
        UUID uid = cmd.eventUid() == null ? UUID.randomUUID() : cmd.eventUid();
        Instant occurredAt = truncateMicros(cmd.occurredAt() == null ? Instant.now() : cmd.occurredAt());
        String chainKey = chainKey(cmd.chainKey(), props.getChain().getEvent());
        failIfFrozen(chainKey);
        lockMapper.lock(chainKey);
        AuditEventEntity existing = eventMapper.findByEventUid(uid);
        if (existing != null) {
            return existing;
        }
        AuditEventEntity tail = eventMapper.findTail(chainKey);
        long seq = tail == null ? 1L : tail.getChainSeq() + 1L;
        String prevHash = tail == null ? ChainHasher.GENESIS : tail.getRowHash();
        String result = cmd.result() == null ? AuditResult.SUCCESS.name() : cmd.result().name();
        String source = cmd.source() == null ? AuditSource.SYNC.name() : cmd.source().name();
        long operatorId = cmd.operatorId() == null ? 0L : cmd.operatorId();
        long orgId = cmd.orgId() == null ? 0L : cmd.orgId();
        Map<String, Object> before = AuditHashFields.normalizeMap(cmd.beforeValue());
        Map<String, Object> after = AuditHashFields.normalizeMap(cmd.afterValue());
        List<Map.Entry<String, Object>> fields = AuditHashFields.event(uid, chainKey, seq, occurredAt,
                operatorId, cmd.operatorName(), orgId, cmd.module(), cmd.action() == null ? null : cmd.action().name(),
                cmd.objectType(), cmd.objectId(), cmd.summary(), before, after, result, cmd.errorCode(),
                cmd.ip(), cmd.userAgent(), cmd.traceId(), cmd.requestPath(), cmd.durationMs(),
                cmd.idempotencyKey(), source);
        String rowHash = ChainHasher.rowHash(fields, prevHash);
        AuditEventEntity entity = new AuditEventEntity();
        entity.setId(idGenerator.nextId());
        entity.setEventUid(uid);
        entity.setChainKey(chainKey);
        entity.setChainSeq(seq);
        entity.setOccurredAt(occurredAt);
        entity.setOperatorId(operatorId);
        entity.setOperatorName(cmd.operatorName());
        entity.setOrgId(orgId);
        entity.setModule(cmd.module());
        entity.setAction(cmd.action() == null ? null : cmd.action().name());
        entity.setObjectType(cmd.objectType());
        entity.setObjectId(cmd.objectId());
        entity.setSummary(cmd.summary());
        entity.setBeforeValue(jsonOrNull(before));
        entity.setAfterValue(jsonOrNull(after));
        entity.setResult(result);
        entity.setErrorCode(cmd.errorCode());
        entity.setIp(cmd.ip());
        entity.setUserAgent(cmd.userAgent());
        entity.setTraceId(cmd.traceId());
        entity.setRequestPath(cmd.requestPath());
        entity.setDurationMs(cmd.durationMs());
        entity.setIdempotencyKey(cmd.idempotencyKey());
        entity.setSource(source);
        entity.setPrevHash(prevHash);
        entity.setRowHash(rowHash);
        entity.setHashAlgo(props.getHash().getAlgo());
        entity.setCreatedAt(Instant.now());
        entity.setCreatedBy(operatorId);
        eventMapper.insert(entity);
        return entity;
    }

    public LoginLogEntity appendLogin(UUID requestedUid, String chainKey, Instant requestedAt, String username,
            Long userId, String loginType, String result, String failReason, String ip, String device,
            String sessionId, String traceId, String userAgent) {
        String key = chainKey(chainKey, props.getChain().getLogin());
        failIfFrozen(key);
        lockMapper.lock(key);
        UUID uid = requestedUid == null ? UUID.randomUUID() : requestedUid;
        LoginLogEntity existing = loginMapper.findByEventUid(uid);
        if (existing != null) {
            return existing;
        }
        Instant occurredAt = truncateMicros(requestedAt == null ? Instant.now() : requestedAt);
        LoginLogEntity tail = loginMapper.findTail(key);
        long seq = tail == null ? 1L : tail.getChainSeq() + 1L;
        String prevHash = tail == null ? ChainHasher.GENESIS : tail.getRowHash();
        List<Map.Entry<String, Object>> fields = AuditHashFields.login(uid, key, seq, occurredAt, username,
                userId, loginType, result, failReason, ip, device, sessionId, traceId, userAgent);
        String rowHash = ChainHasher.rowHash(fields, prevHash);
        LoginLogEntity entity = new LoginLogEntity();
        entity.setId(idGenerator.nextId());
        entity.setEventUid(uid);
        entity.setChainKey(key);
        entity.setChainSeq(seq);
        entity.setOccurredAt(occurredAt);
        entity.setUsername(username);
        entity.setUserId(userId);
        entity.setLoginType(loginType);
        entity.setResult(result);
        entity.setFailReason(failReason);
        entity.setIp(ip);
        entity.setDevice(device);
        entity.setSessionId(sessionId);
        entity.setTraceId(traceId);
        entity.setUserAgent(userAgent);
        entity.setPrevHash(prevHash);
        entity.setRowHash(rowHash);
        entity.setHashAlgo(props.getHash().getAlgo());
        entity.setCreatedAt(occurredAt);
        entity.setCreatedBy(userId == null ? 0L : userId);
        loginMapper.insert(entity);
        return entity;
    }

    public PermChangeEntity appendPermission(String chainKey, UUID eventUid, Long operatorId, String operatorName,
            Long orgId, Long targetUserId, Long targetRoleId, Long targetOrgId, String changeType,
            String objectType, String objectId, Map<String, Object> before, Map<String, Object> after,
            String result, Integer errorCode, String summary, String traceId, String idempotencyKey,
            String source) {
        String key = chainKey(chainKey, props.getChain().getPerm());
        failIfFrozen(key);
        lockMapper.lock(key);
        UUID uid = eventUid == null ? UUID.randomUUID() : eventUid;
        PermChangeEntity existing = permMapper.findByEventUid(uid);
        if (existing != null) {
            return existing;
        }
        Instant occurredAt = truncateMicros(Instant.now());
        PermChangeEntity tail = permMapper.findTail(key);
        long seq = tail == null ? 1L : tail.getChainSeq() + 1L;
        String prevHash = tail == null ? ChainHasher.GENESIS : tail.getRowHash();
        long opId = operatorId == null ? 0L : operatorId;
        long org = orgId == null ? 0L : orgId;
        Map<String, Object> normalizedBefore = AuditHashFields.normalizeMap(before);
        Map<String, Object> normalizedAfter = AuditHashFields.normalizeMap(after);
        String src = source == null ? AuditSource.SYNC.name() : source;
        List<Map.Entry<String, Object>> fields = AuditHashFields.permission(uid, key, seq, occurredAt, opId,
                operatorName, org, targetUserId, targetRoleId, targetOrgId, changeType, objectType, objectId,
                normalizedBefore, normalizedAfter, result, errorCode, summary, traceId, idempotencyKey, src);
        String rowHash = ChainHasher.rowHash(fields, prevHash);
        PermChangeEntity entity = new PermChangeEntity();
        entity.setId(idGenerator.nextId());
        entity.setEventUid(uid);
        entity.setChainKey(key);
        entity.setChainSeq(seq);
        entity.setOccurredAt(occurredAt);
        entity.setOperatorId(opId);
        entity.setOperatorName(operatorName);
        entity.setOrgId(org);
        entity.setTargetUserId(targetUserId);
        entity.setTargetRoleId(targetRoleId);
        entity.setTargetOrgId(targetOrgId);
        entity.setChangeType(changeType);
        entity.setObjectType(objectType);
        entity.setObjectId(objectId);
        entity.setBeforeSnapshot(jsonOrNull(normalizedBefore));
        entity.setAfterSnapshot(jsonOrNull(normalizedAfter));
        entity.setResult(result);
        entity.setErrorCode(errorCode);
        entity.setSummary(summary);
        entity.setTraceId(traceId);
        entity.setIdempotencyKey(idempotencyKey);
        entity.setSource(src);
        entity.setPrevHash(prevHash);
        entity.setRowHash(rowHash);
        entity.setHashAlgo(props.getHash().getAlgo());
        entity.setCreatedAt(occurredAt);
        entity.setCreatedBy(opId);
        permMapper.insert(entity);
        return entity;
    }

    public FinTrailEntity appendFin(String chainKey, String bizType, String bizId, String period, String action,
            java.math.BigDecimal amount, String currency, Long orgId, Long operatorId, String operatorName,
            String summary, Map<String, Object> detail, String result, Integer errorCode, String traceId,
            String source) {
        String key = chainKey(chainKey, props.getChain().getFin());
        failIfFrozen(key);
        lockMapper.lock(key);
        UUID uid = UUID.randomUUID();
        Instant occurredAt = truncateMicros(Instant.now());
        FinTrailEntity tail = finMapper.findTail(key);
        long seq = tail == null ? 1L : tail.getChainSeq() + 1L;
        String prevHash = tail == null ? ChainHasher.GENESIS : tail.getRowHash();
        long org = orgId == null ? 0L : orgId;
        long opId = operatorId == null ? 0L : operatorId;
        Map<String, Object> normalizedDetail = AuditHashFields.normalizeMap(detail);
        String src = source == null ? AuditSource.SYNC.name() : source;
        List<Map.Entry<String, Object>> fields = AuditHashFields.fin(uid, key, seq, occurredAt, bizType, bizId,
                period, action, amount, currency, org, opId, operatorName, summary, normalizedDetail, result,
                errorCode, traceId, src);
        String rowHash = ChainHasher.rowHash(fields, prevHash);
        FinTrailEntity entity = new FinTrailEntity();
        entity.setId(idGenerator.nextId());
        entity.setEventUid(uid);
        entity.setChainKey(key);
        entity.setChainSeq(seq);
        entity.setOccurredAt(occurredAt);
        entity.setBizType(bizType);
        entity.setBizId(bizId);
        entity.setPeriod(period);
        entity.setAction(action);
        entity.setAmount(amount);
        entity.setCurrency(currency);
        entity.setOrgId(org);
        entity.setOperatorId(opId);
        entity.setOperatorName(operatorName);
        entity.setSummary(summary);
        entity.setDetail(jsonOrNull(normalizedDetail));
        entity.setResult(result);
        entity.setErrorCode(errorCode);
        entity.setTraceId(traceId);
        entity.setSource(src);
        entity.setPrevHash(prevHash);
        entity.setRowHash(rowHash);
        entity.setHashAlgo(props.getHash().getAlgo());
        entity.setCreatedAt(occurredAt);
        entity.setCreatedBy(opId);
        finMapper.insert(entity);
        return entity;
    }

    private static String chainKey(String requested, String defaultKey) {
        if (requested != null && !requested.isBlank()) {
            return requested;
        }
        return defaultKey;
    }

    private void failIfFrozen(String chainKey) {
        if (freezeRegistry.isFrozen(chainKey)) {
            throw new com.eaio.common.exception.BusinessException(
                    com.eaio.audit.api.AuditErrorCode.AUDIT_CHAIN_FROZEN);
        }
    }

    private static Instant truncateMicros(Instant instant) {
        return instant.truncatedTo(ChronoUnit.MICROS);
    }

    private static String jsonOrNull(Map<String, Object> value) {
        return value == null ? null : JsonUtils.toJson(value);
    }

}
