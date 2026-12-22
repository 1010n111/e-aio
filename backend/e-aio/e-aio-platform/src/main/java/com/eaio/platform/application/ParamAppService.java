package com.eaio.platform.application;

import java.time.Instant;
import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Optional;

import com.baomidou.mybatisplus.core.metadata.IPage;
import com.eaio.common.api.ErrorCode;
import com.eaio.common.api.PageResult;
import com.eaio.common.exception.BusinessException;
import com.eaio.common.id.IdGenerator;
import com.eaio.platform.api.PlatformErrorCode;
import com.eaio.platform.api.dto.ParamDTO;
import com.eaio.platform.api.dto.ParamQuery;
import com.eaio.platform.api.dto.ParamSaveCmd;
import com.eaio.platform.api.dto.ParamWithSourceDTO;
import com.eaio.platform.application.event.PlatformEventPublisher;
import com.eaio.platform.application.param.ParamContextProvider;
import com.eaio.platform.application.param.ParamCryptoKeys;
import com.eaio.platform.application.param.ParamDtoMapper;
import com.eaio.platform.application.param.ParamResolver;
import com.eaio.platform.application.param.ResolvedParam;
import com.eaio.platform.domain.param.ParamChangeLogItem;
import com.eaio.platform.domain.param.ParamContext;
import com.eaio.platform.domain.param.ParamItem;
import com.eaio.platform.domain.param.ParamLevel;
import com.eaio.platform.domain.param.ParamOverlayResolver;
import com.eaio.platform.domain.param.ParamValueCipher;
import com.eaio.platform.domain.param.ParamValueCodec;
import com.eaio.platform.domain.param.ParamValueType;
import com.eaio.platform.events.ParamChangedEvent;
import com.eaio.platform.infrastructure.persistence.ParamStore;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.slf4j.MDC;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

@Service
public class ParamAppService {

    private static final Logger log = LoggerFactory.getLogger(ParamAppService.class);

    private static final String DEFAULT_GROUP = "default";
    private static final String CHANGE_ADD = "ADD";
    private static final String CHANGE_UP = "UP";
    private static final String CHANGE_DEL = "DEL";

    private final ParamStore store;
    private final ParamResolver resolver;
    private final ParamContextProvider contexts;
    private final ParamDtoMapper dtoMapper;
    private final ParamCryptoKeys cryptoKeys;
    private final PlatformEventPublisher publisher;
    private final IdGenerator idGenerator;

    public ParamAppService(ParamStore store, ParamResolver resolver, ParamContextProvider contexts,
            ParamDtoMapper dtoMapper, ParamCryptoKeys cryptoKeys, PlatformEventPublisher publisher,
            IdGenerator idGenerator) {
        this.store = store;
        this.resolver = resolver;
        this.contexts = contexts;
        this.dtoMapper = dtoMapper;
        this.cryptoKeys = cryptoKeys;
        this.publisher = publisher;
        this.idGenerator = idGenerator;
    }


    public PageResult<ParamWithSourceDTO> page(ParamQuery query) {
        IPage<ParamItem> page = store.page(query);
        List<ParamWithSourceDTO> records = new ArrayList<>(page.getRecords().size());
        for (ParamItem row : page.getRecords()) {
            List<ParamItem> candidates = resolver.candidates(row.getParamKey());
            records.add(new ParamWithSourceDTO(row.getParamKey(),
                    dtoMapper.maskSecret(row), "DB", row.getParamLevel(),
                    candidates.stream().map(dtoMapper::toDto).toList(), row.isHotReload()));
        }
        return PageResult.from(page.getCurrent(), page.getSize(), page.getTotal(), records);
    }

    public ParamWithSourceDTO effective(String paramKey, String paramLevel, Long ownerId) {
        List<ParamItem> candidates = resolver.candidates(paramKey);
        ParamContext context = contextOf(paramLevel, ownerId);
        Optional<ParamItem> winner = ParamOverlayResolver.effective(candidates, context);
        if (winner.isEmpty()) {
            throw new BusinessException(PlatformErrorCode.PARAM_NOT_FOUND,
                    "参数不存在或在该上下文下不可见：" + paramKey);
        }
        ParamItem row = winner.get();
        return new ParamWithSourceDTO(paramKey, dtoMapper.maskSecret(row), "DB", row.getParamLevel(),
                candidates.stream().map(dtoMapper::toDto).toList(), row.isHotReload());
    }

    public List<ParamWithSourceDTO> listByGroup(String paramGroup) {
        List<ParamItem> rows = paramGroup == null || paramGroup.isBlank()
                ? resolver.allRows()
                : resolver.rowsByGroup(paramGroup);
        Map<String, List<ParamItem>> byKey = groupByKey(rows);
        List<ParamWithSourceDTO> result = new ArrayList<>();
        for (ParamItem row : rows) {
            List<ParamItem> candidates = byKey.getOrDefault(row.getParamKey(), List.of());
            result.add(new ParamWithSourceDTO(row.getParamKey(), dtoMapper.maskSecret(row), "DB",
                    row.getParamLevel(), candidates.stream().map(dtoMapper::toDto).toList(), row.isHotReload()));
        }
        return result;
    }

    public List<ParamDTO> listRowsByGroup(String paramGroup) {
        List<ParamItem> rows = paramGroup == null || paramGroup.isBlank()
                ? resolver.allRows()
                : resolver.rowsByGroup(paramGroup);
        return rows.stream().map(dtoMapper::toDto).toList();
    }


    @Transactional
    public ParamDTO add(ParamSaveCmd cmd) {
        ParamLevel level = levelOf(cmd);
        ParamValueType type = ParamValueType.fromName(cmd.valueType());
        String value = ParamValueCodec.normalize(cmd.paramValue(), type);
        if (store.rowByKeyLevelOwner(cmd.paramKey(), level.name(), cmd.ownerId()) != null) {
            throw new BusinessException(PlatformErrorCode.PARAM_DUPLICATED,
                    "参数已存在：" + cmd.paramKey() + "（级别 " + level + "，归属 " + cmd.ownerId() + "）");
        }
        long operator = contexts.current().userId();
        ParamItem item = new ParamItem();
        item.setId(idGenerator.nextId());
        item.setParamKey(cmd.paramKey().trim());
        item.setParamLevel(level.name());
        item.setOwnerId(cmd.ownerId());
        item.setValueType(type.name());
        item.setParamGroup(cmd.paramGroup() == null || cmd.paramGroup().isBlank() ? DEFAULT_GROUP : cmd.paramGroup());
        item.setRemark(cmd.remark());
        item.setEncrypted(type.secret());
        item.setBuiltin(false);
        item.setHotReload(true);
        item.setParamValue(type.secret() ? ParamValueCipher.encrypt(value, cryptoKeys.key()) : value);
        item.setCreatedAt(Instant.now());
        item.setCreatedBy(operator);
        item.setVersion(0);
        item.setDeleted(false);
        store.insert(item);
        appendLog(item, null, item.getParamValue(), operator, type);
        publishChanged(CHANGE_ADD, item);
        return dtoMapper.toDto(item);
    }

    @Transactional
    public ParamDTO up(ParamSaveCmd cmd) {
        ParamLevel level = levelOf(cmd);
        ParamValueType type = ParamValueType.fromName(cmd.valueType());
        String value = ParamValueCodec.normalize(cmd.paramValue(), type);
        if (cmd.version() == null) {
            throw new BusinessException(ErrorCode.DATA_CONFLICT, "更新参数必须带 version（乐观锁，P1 册 5.3）");
        }
        ParamItem existing = store.rowByKeyLevelOwner(cmd.paramKey(), level.name(), cmd.ownerId());
        if (existing == null) {
            throw new BusinessException(PlatformErrorCode.PARAM_NOT_FOUND, "参数不存在：" + cmd.paramKey());
        }
        String oldValue = existing.getParamValue();
        String oldType = existing.getValueType();
        long operator = contexts.current().userId();
        existing.setValueType(type.name());
        existing.setParamGroup(cmd.paramGroup() == null || cmd.paramGroup().isBlank() ? DEFAULT_GROUP : cmd.paramGroup());
        existing.setRemark(cmd.remark());
        boolean blankValue = cmd.paramValue() == null || cmd.paramValue().isBlank();
        if (blankValue && !type.name().equals(oldType)) {
            throw new BusinessException(PlatformErrorCode.PARAM_TYPE_MISMATCH,
                    "值类型由 " + oldType + " 改为 " + type.name() + " 时必须给出新值：" + cmd.paramKey());
        }
        if (!blankValue) {
            existing.setParamValue(type.secret() ? ParamValueCipher.encrypt(value, cryptoKeys.key()) : value);
        }
        existing.setEncrypted(type.secret());
        existing.setUpdatedAt(Instant.now());
        existing.setUpdatedBy(operator);
        existing.setVersion(cmd.version());
        if (store.updateById(existing) == 0) {
            throw new BusinessException(ErrorCode.DATA_CONFLICT,
                    "参数已被他人修改（version 过期）：" + cmd.paramKey());
        }
        appendLog(existing, oldValue, existing.getParamValue(), operator, type);
        publishChanged(CHANGE_UP, existing);
        return dtoMapper.toDto(existing);
    }

    @Transactional
    public void del(long id, int version) {
        ParamItem existing = store.rowById(id);
        if (existing == null) {
            throw new BusinessException(PlatformErrorCode.PARAM_NOT_FOUND, "参数不存在：id=" + id);
        }
        if (existing.isBuiltin()) {
            throw new BusinessException(PlatformErrorCode.PARAM_BUILTIN_READONLY,
                    "平台内置参数不可删除：" + existing.getParamKey());
        }
        if (existing.getVersion() == null || existing.getVersion() != version) {
            throw new BusinessException(ErrorCode.DATA_CONFLICT, "参数已被他人修改（version 过期）：id=" + id);
        }
        long operator = contexts.current().userId();
        store.deleteById(existing);
        appendLog(existing, existing.getParamValue(), null, operator,
                ParamValueType.fromName(existing.getValueType()));
        publishChanged(CHANGE_DEL, existing);
    }

    @Transactional
    public ParamDTO setFromModule(ParamSaveCmd cmd) {
        if (levelOf(cmd) == ParamLevel.SYSTEM) {
            throw new BusinessException(PlatformErrorCode.PARAM_SCOPE_INVALID,
                    "模块不得写 SYSTEM 级参数（只能 ORG/USER 级）：" + cmd.paramKey());
        }
        ParamItem existing = store.rowByKeyLevelOwner(cmd.paramKey(), levelOf(cmd).name(), cmd.ownerId());
        return existing == null ? add(cmd) : up(cmd);
    }

    public void refresh(String key) {
        if (key == null || key.isBlank()) {
            resolver.invalidateAll();
            return;
        }
        if (resolver.candidates(key).isEmpty()) {
            throw new BusinessException(PlatformErrorCode.PARAM_NOT_FOUND, "参数不存在：" + key);
        }
        resolver.invalidate(key);
    }


    public ParamDTO get(String key) {
        ResolvedParam resolved = resolver.resolve(key, contexts.current())
                .orElseThrow(() -> new BusinessException(PlatformErrorCode.PARAM_NOT_FOUND, "参数不存在：" + key));
        return toDto(resolved);
    }

    public ResolvedParam resolveOrDefault(String key, String defaultValue) {
        return resolver.resolveOrDefault(key, defaultValue, contexts.current());
    }

    public Map<String, ParamDTO> getAll() {
        ParamContext context = contexts.current();
        Map<String, ParamDTO> snapshot = new LinkedHashMap<>();
        for (Map.Entry<String, List<ParamItem>> entry : groupByKey(resolver.allRows()).entrySet()) {
            ParamOverlayResolver.effective(entry.getValue(), context)
                    .ifPresent(row -> snapshot.put(entry.getKey(), new ParamDTO(row.getId(), row.getParamKey(),
                            row.getParamLevel(), row.getOwnerId(), dtoMapper.maskSecret(row), row.getValueType(),
                            row.getParamGroup(), row.isEncrypted(), row.isBuiltin(), row.isHotReload(),
                            row.getVersion() == null ? 0 : row.getVersion(), row.getUpdatedAt())));
        }
        return snapshot;
    }


    private ParamDTO toDto(ResolvedParam resolved) {
        ParamItem row = resolved.row();
        if (row == null) {
            return new ParamDTO(0L, resolved.key(), null, 0L, resolved.value(), null, null, false, false,
                    resolved.hotReload(), 0, null);
        }
        return new ParamDTO(row.getId(), row.getParamKey(), row.getParamLevel(), row.getOwnerId(),
                dtoMapper.maskSecret(row), row.getValueType(), row.getParamGroup(), row.isEncrypted(),
                row.isBuiltin(), row.isHotReload(), row.getVersion() == null ? 0 : row.getVersion(),
                row.getUpdatedAt());
    }

    private ParamLevel levelOf(ParamSaveCmd cmd) {
        ParamLevel level = ParamLevel.fromName(cmd.paramLevel());
        if (!level.accepts(cmd.ownerId())) {
            throw new BusinessException(PlatformErrorCode.PARAM_SCOPE_INVALID,
                    "参数归属与级别不符：" + level + " 级要求 ownerId "
                            + (level == ParamLevel.SYSTEM ? "= 0" : "> 0") + "，实际 " + cmd.ownerId());
        }
        return level;
    }

    private ParamContext contextOf(String paramLevel, Long ownerId) {
        if (paramLevel == null || paramLevel.isBlank()) {
            return contexts.current();
        }
        ParamLevel level = ParamLevel.fromName(paramLevel);
        long owner = ownerId == null ? 0L : ownerId;
        if (!level.accepts(owner)) {
            throw new BusinessException(PlatformErrorCode.PARAM_SCOPE_INVALID,
                    "参数归属与级别不符：" + level + " 级要求 ownerId "
                            + (level == ParamLevel.SYSTEM ? "= 0" : "> 0") + "，实际 " + owner);
        }
        return switch (level) {
            case SYSTEM -> ParamContext.systemOnly();
            case ORG -> new ParamContext(owner, 0L);
            case USER -> new ParamContext(0L, owner);
        };
    }

    private static Map<String, List<ParamItem>> groupByKey(List<ParamItem> rows) {
        Map<String, List<ParamItem>> byKey = new LinkedHashMap<>();
        for (ParamItem row : rows) {
            byKey.computeIfAbsent(row.getParamKey(), key -> new ArrayList<>()).add(row);
        }
        return byKey;
    }

    private void appendLog(ParamItem row, String oldStoredValue, String newStoredValue, long operator,
            ParamValueType type) {
        ParamChangeLogItem logItem = new ParamChangeLogItem();
        logItem.setId(idGenerator.nextId());
        logItem.setParamId(row.getId());
        logItem.setParamKey(row.getParamKey());
        logItem.setParamLevel(row.getParamLevel());
        logItem.setOwnerId(row.getOwnerId());
        if (type.secret()) {
            logItem.setOldValue(oldStoredValue == null ? null : ParamValueCipher.masked());
            logItem.setNewValue(newStoredValue == null ? null : ParamValueCipher.masked());
        } else {
            logItem.setOldValue(oldStoredValue);
            logItem.setNewValue(newStoredValue);
        }
        logItem.setOperatorId(operator);
        logItem.setTraceId(MDC.get("traceId"));
        logItem.setCreatedAt(Instant.now());
        logItem.setCreatedBy(operator);
        store.appendLog(logItem);
    }

    private void publishChanged(String changeType, ParamItem row) {
        publisher.publish(new ParamChangedEvent(idGenerator.nextStr(), Instant.now(), changeType, row.getParamKey(),
                row.getParamLevel(), row.getOwnerId()));
        log.info("参数变更：type={} key={} level={} ownerId={}", changeType, row.getParamKey(),
                row.getParamLevel(), row.getOwnerId());
    }
}
