package com.eaio.audit.application;

import com.eaio.audit.api.AuditChainApi;
import com.eaio.audit.api.AuditErrorCode;
import com.eaio.audit.api.dto.ChainRootDTO;
import com.eaio.audit.api.dto.ChainVerifyCmd;
import com.eaio.audit.api.dto.ChainVerifyResultDTO;
import com.eaio.audit.api.dto.ProofExportCmd;
import com.eaio.audit.config.AuditProperties;
import com.eaio.audit.domain.AuditHashFields;
import com.eaio.audit.domain.ChainHasher;
import com.eaio.audit.infrastructure.persistence.entity.AlertEntity;
import com.eaio.audit.infrastructure.persistence.entity.AuditEventEntity;
import com.eaio.audit.infrastructure.persistence.entity.ChainRootEntity;
import com.eaio.audit.infrastructure.persistence.entity.FinTrailEntity;
import com.eaio.audit.infrastructure.persistence.entity.LoginLogEntity;
import com.eaio.audit.infrastructure.persistence.entity.PermChangeEntity;
import com.eaio.audit.infrastructure.persistence.mapper.AuditAlertMapper;
import com.eaio.audit.infrastructure.persistence.mapper.AuditEventMapper;
import com.eaio.audit.infrastructure.persistence.mapper.ChainRootMapper;
import com.eaio.audit.infrastructure.persistence.mapper.FinTrailMapper;
import com.eaio.audit.infrastructure.persistence.mapper.LoginLogMapper;
import com.eaio.audit.infrastructure.persistence.mapper.PermChangeMapper;
import com.eaio.common.exception.BusinessException;
import com.eaio.common.id.IdGenerator;
import java.math.BigDecimal;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.time.Instant;
import java.time.ZoneOffset;
import java.time.format.DateTimeFormatter;
import java.time.temporal.ChronoUnit;
import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.UUID;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.boot.autoconfigure.condition.ConditionalOnProperty;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

@Service
@ConditionalOnProperty(name = "spring.datasource.url")
public class AuditChainService implements AuditChainApi {
    private static final Logger log = LoggerFactory.getLogger(AuditChainService.class);
    private static final DateTimeFormatter FILE_TIME = DateTimeFormatter
            .ofPattern("yyyyMMddHHmmss").withZone(ZoneOffset.UTC);

    private final AuditEventMapper eventMapper;
    private final LoginLogMapper loginMapper;
    private final PermChangeMapper permMapper;
    private final FinTrailMapper finMapper;
    private final ChainRootMapper rootMapper;
    private final AuditAlertMapper alertMapper;
    private final ChainFreezeRegistry freezeRegistry;
    private final AuditAlertNotificationService notificationService;
    private final AuditProperties props;
    private final IdGenerator idGenerator;

    public AuditChainService(AuditEventMapper eventMapper, LoginLogMapper loginMapper,
            PermChangeMapper permMapper, FinTrailMapper finMapper, ChainRootMapper rootMapper,
            AuditAlertMapper alertMapper, ChainFreezeRegistry freezeRegistry, AuditProperties props,
            IdGenerator idGenerator, AuditAlertNotificationService notificationService) {
        this.eventMapper = eventMapper;
        this.loginMapper = loginMapper;
        this.permMapper = permMapper;
        this.finMapper = finMapper;
        this.rootMapper = rootMapper;
        this.alertMapper = alertMapper;
        this.freezeRegistry = freezeRegistry;
        this.notificationService = notificationService;
        this.props = props;
        this.idGenerator = idGenerator;
    }

    @Override
    @Transactional
    public ChainVerifyResultDTO verify(ChainVerifyCmd cmd) {
        if (cmd == null || cmd.chainKey() == null || cmd.chainKey().isBlank()) {
            throw new BusinessException(AuditErrorCode.AUDIT_CHAIN_RANGE_INVALID, "chainKey 不能为空");
        }
        String chainKey = cmd.chainKey();
        long tailSeq = tailSeq(chainKey);
        long fromSeq = cmd.fromSeq() <= 0 ? 1 : cmd.fromSeq();
        long toSeq = cmd.toSeq() <= 0 ? tailSeq : cmd.toSeq();
        if (toSeq < fromSeq) {
            throw new BusinessException(AuditErrorCode.AUDIT_CHAIN_RANGE_INVALID,
                    "校验区间非法: " + fromSeq + ".." + toSeq);
        }
        if (toSeq - fromSeq + 1 > props.getVerify().getMaxRows()) {
            throw new BusinessException(AuditErrorCode.AUDIT_PROOF_RANGE_INVALID);
        }
        long started = System.currentTimeMillis();
        String previousHash = previousHash(chainKey, fromSeq);
        long checked = 0;
        for (long seq = fromSeq; seq <= toSeq; seq++) {
            Row row = load(chainKey, seq);
            if (row == null) {
                return fail(chainKey, fromSeq, toSeq, checked, seq, "SEQ_GAP", previousHash, null, started);
            }
            checked++;
            if (row.hashAlgo() == null || !ChainHasher.ALGO_SHA256.equals(row.hashAlgo())) {
                throw new BusinessException(AuditErrorCode.AUDIT_HASH_ALGO_UNSUPPORTED,
                        "不支持的哈希算法: " + row.hashAlgo());
            }
            if (!previousHash.equals(row.prevHash())) {
                return fail(chainKey, fromSeq, toSeq, checked, seq, "PREV_HASH_MISMATCH", previousHash,
                        row.prevHash(), started);
            }
            if (cmd.fullRecalc()) {
                String expected = ChainHasher.rowHash(row.fields(), row.prevHash());
                if (!expected.equals(row.rowHash())) {
                    return fail(chainKey, fromSeq, toSeq, checked, seq, "ROW_HASH_MISMATCH", expected,
                            row.rowHash(), started);
                }
            }
            previousHash = row.rowHash();
        }
        long elapsed = System.currentTimeMillis() - started;
        saveRoot(chainKey, fromSeq, toSeq, previousHash, checked, true, null, null, elapsed);
        return new ChainVerifyResultDTO(chainKey, fromSeq, toSeq, true, checked, null, null,
                previousHash, previousHash, elapsed);
    }

    @Override
    public ChainRootDTO latestRoot(String chainKey) {
        if (chainKey == null || chainKey.isBlank()) {
            throw new BusinessException(AuditErrorCode.AUDIT_CHAIN_RANGE_INVALID, "chainKey 不能为空");
        }
        ChainRootEntity root = rootMapper.findLatest(chainKey);
        if (root == null) {
            return null;
        }
        return new ChainRootDTO(root.getChainKey(), root.getFromSeq(), root.getToSeq(), root.getRootHash(),
                root.getComputedAt(), Boolean.TRUE.equals(root.getVerified()), root.getMismatchSeq());
    }

    @Override
    public String exportProof(ProofExportCmd cmd) {
        if (cmd == null || cmd.chainKey() == null || cmd.chainKey().isBlank()
                || cmd.reason() == null || cmd.reason().isBlank()) {
            throw new BusinessException(AuditErrorCode.AUDIT_WRITE_ARGUMENT_INVALID, "证明导出参数不完整");
        }
        long tail = tailSeq(cmd.chainKey());
        long from = cmd.fromSeq() <= 0 ? 1 : cmd.fromSeq();
        long to = cmd.toSeq() <= 0 ? tail : cmd.toSeq();
        if (to < from) {
            throw new BusinessException(AuditErrorCode.AUDIT_PROOF_RANGE_INVALID);
        }
        if (to - from + 1 > props.getVerify().getMaxRows()) {
            throw new BusinessException(AuditErrorCode.AUDIT_PROOF_RANGE_INVALID);
        }
        String taskId = idGenerator.nextId() + "";
        try {
            Path dir = Path.of(props.getProof().getDir());
            Files.createDirectories(dir);
            String base = "audit-proof-" + safe(cmd.chainKey()) + "-" + from + "-" + to + "-"
                    + FILE_TIME.format(Instant.now());
            StringBuilder body = new StringBuilder();
            List<Row> rows = new ArrayList<>();
            for (long seq = from; seq <= to; seq++) {
                Row row = load(cmd.chainKey(), seq);
                if (row != null) {
                    rows.add(row);
                }
            }
            String firstPrev = rows.isEmpty() ? ChainHasher.GENESIS : rows.get(0).prevHash();
            String lastHash = rows.isEmpty() ? ChainHasher.GENESIS : rows.get(rows.size() - 1).rowHash();
            Map<String, Object> header = new LinkedHashMap<>();
            header.put("type", "PROOF_HEADER");
            header.put("chainKey", cmd.chainKey());
            header.put("fromSeq", from);
            header.put("toSeq", to);
            header.put("rowCount", rows.size());
            header.put("algo", ChainHasher.ALGO_SHA256);
            header.put("prevHashOfFirst", firstPrev);
            header.put("rootHashOfLast", lastHash);
            header.put("generatedAt", Instant.now().truncatedTo(ChronoUnit.MICROS).toString());
            header.put("generatedBy", "0");
            header.put("generator", "e-aio/audit");
            header.put("spec", "DD-P1-5-audit-3.6.1");
            body.append(com.eaio.common.json.JsonUtils.toJson(header)).append('\n');
            for (Row row : rows) {
                Map<String, Object> item = new LinkedHashMap<>();
                item.put("type", "ROW");
                item.put("chainSeq", row.seq());
                item.put("eventUid", row.eventUid());
                item.put("occurredAt", row.occurredAt());
                item.put("prevHash", row.prevHash());
                item.put("rowHash", row.rowHash());
                item.put("canonicalJson", com.eaio.audit.domain.CanonicalJson.write(row.fields()));
                body.append(com.eaio.common.json.JsonUtils.toJson(item)).append('\n');
            }
            String bodySha = ChainHasher.sha256Hex(body.toString());
            Map<String, Object> footer = new LinkedHashMap<>();
            footer.put("type", "PROOF_FOOTER");
            footer.put("rootId", null);
            footer.put("computedAt", Instant.now().toString());
            footer.put("verified", true);
            footer.put("rowCount", rows.size());
            footer.put("fileSha256", bodySha);
            body.append(com.eaio.common.json.JsonUtils.toJson(footer)).append('\n');
            Files.writeString(dir.resolve(base + ".jsonl"), body.toString(), StandardCharsets.UTF_8);
            Files.writeString(dir.resolve(base + ".jsonl.sha256"), ChainHasher.sha256Hex(body.toString()) + "  "
                    + base + ".jsonl\n", StandardCharsets.UTF_8);
            Files.writeString(dir.resolve("README-proof.md"),
                    "# Audit proof verification\n\n1. Verify the JSONL checksum.\n"
                            + "2. For every ROW compute SHA-256(canonicalJson || prevHash) as lowercase hex.\n"
                            + "3. Check the first prevHash and that each rowHash links to the next prevHash.\n",
                    StandardCharsets.UTF_8);
        } catch (java.io.IOException ex) {
            log.error("导出证明包失败 chainKey={}", cmd.chainKey(), ex);
            throw new BusinessException(AuditErrorCode.AUDIT_WRITE_BLOCKED, "证明包生成失败", ex);
        }
        return taskId;
    }

    @Transactional
    public ChainVerifyResultDTO unfreeze(com.eaio.audit.api.dto.UnfreezeCmd cmd) {
        if (cmd == null || cmd.chainKey() == null || cmd.chainKey().isBlank()
                || cmd.reason() == null || cmd.reason().isBlank()
                || cmd.confirmToken() == null || cmd.confirmToken().isBlank()) {
            throw new BusinessException(AuditErrorCode.AUDIT_WRITE_ARGUMENT_INVALID,
                    "解冻必须提供 chainKey、reason 与 confirmToken");
        }
        long tail = tailSeq(cmd.chainKey());
        ChainRootEntity root = saveRoot(cmd.chainKey(), Math.max(1, tail), Math.max(1, tail),
                tail == 0 ? ChainHasher.GENESIS : previousHash(cmd.chainKey(), tail + 1), 0, false,
                tail == 0 ? 0L : tail, "UNFREEZE", 0);
        freezeRegistry.unfreeze(cmd.chainKey());
        return new ChainVerifyResultDTO(cmd.chainKey(), root.getFromSeq(), root.getToSeq(), false, 0,
                root.getMismatchSeq(), "UNFREEZE", null, null, 0);
    }

    long tailSeq(String chainKey) {
        if (isLogin(chainKey)) {
            LoginLogEntity tail = loginMapper.findTail(chainKey);
            return tail == null ? 0 : tail.getChainSeq();
        }
        if (isPerm(chainKey)) {
            PermChangeEntity tail = permMapper.findTail(chainKey);
            return tail == null ? 0 : tail.getChainSeq();
        }
        if (isFin(chainKey)) {
            FinTrailEntity tail = finMapper.findTail(chainKey);
            return tail == null ? 0 : tail.getChainSeq();
        }
        AuditEventEntity tail = eventMapper.findTail(chainKey);
        return tail == null ? 0 : tail.getChainSeq();
    }

    private String previousHash(String chainKey, long fromSeq) {
        if (fromSeq <= 1) {
            return ChainHasher.GENESIS;
        }
        Row prior = load(chainKey, fromSeq - 1);
        if (prior != null) {
            return prior.rowHash();
        }
        ChainRootEntity root = rootMapper.findPreviousRoot(chainKey, fromSeq);
        if (root != null && root.getToSeq() != null && root.getToSeq() == fromSeq - 1) {
            return root.getRootHash();
        }
        if (root != null && root.getToSeq() != null && root.getToSeq() < fromSeq - 1) {
            throw new BusinessException(AuditErrorCode.AUDIT_CHAIN_RANGE_INVALID,
                    "校验区间不连续，缺少中间区间");
        }
        return ChainHasher.GENESIS;
    }

    private ChainVerifyResultDTO fail(String chainKey, long fromSeq, long toSeq, long checked, long seq,
            String type, String expected, String actual, long started) {
        long elapsed = System.currentTimeMillis() - started;
        ChainRootEntity root = saveRoot(chainKey, fromSeq, toSeq, expected, checked, false, seq, type, elapsed);
        freezeRegistry.freeze(chainKey, seq, root.getId(), "哈希链校验失败: " + type);
        if (props.getVerify().isAlertOnFail()) {
            writeChainBrokenAlert(chainKey, seq, type, expected, actual);
        }
        log.error("审计哈希链校验失败 chainKey={} mismatchSeq={} type={}", chainKey, seq, type);
        return new ChainVerifyResultDTO(chainKey, fromSeq, toSeq, false, checked, seq, type, expected, actual,
                elapsed);
    }

    private void writeChainBrokenAlert(String chainKey, long seq, String type, String expected, String actual) {
        Instant now = Instant.now().truncatedTo(ChronoUnit.MICROS);
        AlertEntity alert = new AlertEntity();
        alert.setId(idGenerator.nextId());
        alert.setRuleCode("CHAIN_BROKEN");
        alert.setLevel(3);
        String window = now.truncatedTo(ChronoUnit.HOURS).toString();
        alert.setFingerprint(ChainHasher.sha256Hex("CHAIN_BROKEN|" + chainKey + "|" + seq + "|" + window));
        alert.setSubjectKey(chainKey);
        alert.setChainKey(chainKey);
        alert.setWindowStart(now.truncatedTo(ChronoUnit.HOURS));
        alert.setHitValue(BigDecimal.ONE);
        alert.setDetail("哈希链校验失败 mismatchSeq=" + seq + " type=" + type + " expected=" + expected
                + " actual=" + actual);
        alert.setNotifyChannel("SITE");
        notificationService.prepare(alert);
        alert.setAckStatus("OPEN");
        alert.setCreatedAt(now);
        alert.setCreatedBy(0L);
        alertMapper.insertIfAbsent(alert);
    }

    private ChainRootEntity saveRoot(String chainKey, long fromSeq, long toSeq, String rootHash, long rowCount,
            boolean verified, Long mismatchSeq, String mismatchType, long elapsed) {
        Instant now = Instant.now().truncatedTo(ChronoUnit.MICROS);
        ChainRootEntity root = new ChainRootEntity();
        root.setId(idGenerator.nextId());
        root.setChainKey(chainKey);
        root.setFromSeq(fromSeq);
        root.setToSeq(toSeq);
        root.setRootHash(rootHash == null ? ChainHasher.GENESIS : rootHash);
        root.setComputedAt(now);
        root.setRowCount(rowCount);
        root.setVerified(verified);
        root.setMismatchSeq(mismatchSeq);
        root.setMismatchType(mismatchType);
        root.setElapsedMs((int) Math.min(Integer.MAX_VALUE, elapsed));
        root.setJobRunId("verify-" + now);
        root.setCreatedAt(now);
        root.setCreatedBy(0L);
        rootMapper.insert(root);
        return root;
    }

    private Row load(String chainKey, long seq) {
        if (isLogin(chainKey)) {
            LoginLogEntity e = loginMapper.findBySeq(chainKey, seq);
            if (e == null) {
                return null;
            }
            return new Row(seq, e.getEventUid(), e.getChainKey(), e.getOccurredAt(), e.getPrevHash(),
                    e.getRowHash(), e.getHashAlgo(),
                    AuditHashFields.login(e.getEventUid(), e.getChainKey(), seq, e.getOccurredAt(),
                            e.getUsername(), e.getUserId(), e.getLoginType(), e.getResult(), e.getFailReason(),
                            e.getIp(), e.getDevice(), e.getSessionId(), e.getTraceId(), e.getUserAgent()));
        }
        if (isPerm(chainKey)) {
            PermChangeEntity e = permMapper.findBySeq(chainKey, seq);
            if (e == null) {
                return null;
            }
            long opId = e.getOperatorId() == null ? 0L : e.getOperatorId();
            long org = e.getOrgId() == null ? 0L : e.getOrgId();
            return new Row(seq, e.getEventUid(), e.getChainKey(), e.getOccurredAt(), e.getPrevHash(),
                    e.getRowHash(), e.getHashAlgo(),
                    AuditHashFields.permission(e.getEventUid(), e.getChainKey(), seq, e.getOccurredAt(), opId,
                            e.getOperatorName(), org, e.getTargetUserId(), e.getTargetRoleId(),
                            e.getTargetOrgId(), e.getChangeType(), e.getObjectType(), e.getObjectId(),
                            AuditHashFields.parseJson(e.getBeforeSnapshot()),
                            AuditHashFields.parseJson(e.getAfterSnapshot()), e.getResult(), e.getErrorCode(),
                            e.getSummary(), e.getTraceId(), e.getIdempotencyKey(), e.getSource()));
        }
        if (isFin(chainKey)) {
            FinTrailEntity e = finMapper.findBySeq(chainKey, seq);
            if (e == null) {
                return null;
            }
            long org = e.getOrgId() == null ? 0L : e.getOrgId();
            long opId = e.getOperatorId() == null ? 0L : e.getOperatorId();
            return new Row(seq, e.getEventUid(), e.getChainKey(), e.getOccurredAt(), e.getPrevHash(),
                    e.getRowHash(), e.getHashAlgo(),
                    AuditHashFields.fin(e.getEventUid(), e.getChainKey(), seq, e.getOccurredAt(),
                            e.getBizType(), e.getBizId(), e.getPeriod(), e.getAction(), e.getAmount(),
                            e.getCurrency(), org, opId, e.getOperatorName(), e.getSummary(),
                            AuditHashFields.parseJson(e.getDetail()), e.getResult(), e.getErrorCode(),
                            e.getTraceId(), e.getSource()));
        }
        AuditEventEntity e = eventMapper.findBySeq(chainKey, seq);
        if (e == null) {
            return null;
        }
        long opId = e.getOperatorId() == null ? 0L : e.getOperatorId();
        long org = e.getOrgId() == null ? 0L : e.getOrgId();
        return new Row(seq, e.getEventUid(), e.getChainKey(), e.getOccurredAt(), e.getPrevHash(),
                e.getRowHash(), e.getHashAlgo(),
                AuditHashFields.event(e.getEventUid(), e.getChainKey(), seq, e.getOccurredAt(), opId,
                        e.getOperatorName(), org, e.getModule(), e.getAction(), e.getObjectType(),
                        e.getObjectId(), e.getSummary(), AuditHashFields.parseJson(e.getBeforeValue()),
                        AuditHashFields.parseJson(e.getAfterValue()), e.getResult(), e.getErrorCode(),
                        e.getIp(), e.getUserAgent(), e.getTraceId(), e.getRequestPath(), e.getDurationMs(),
                        e.getIdempotencyKey(), e.getSource()));
    }

    private static boolean isLogin(String chainKey) {
        return chainKey.startsWith("LOGIN");
    }

    private static boolean isPerm(String chainKey) {
        return chainKey.startsWith("PERM");
    }

    private static boolean isFin(String chainKey) {
        return chainKey.startsWith("FIN");
    }

    private static String safe(String value) {
        return value.replaceAll("[^A-Za-z0-9_.:-]", "_");
    }

    private record Row(long seq, UUID eventUid, String chainKey, Instant occurredAt, String prevHash,
            String rowHash, String hashAlgo, List<Map.Entry<String, Object>> fields) {
    }
}
