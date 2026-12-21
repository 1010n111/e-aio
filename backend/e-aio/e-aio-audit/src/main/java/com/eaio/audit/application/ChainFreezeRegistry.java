package com.eaio.audit.application;

import com.baomidou.mybatisplus.core.conditions.query.QueryWrapper;
import com.eaio.audit.infrastructure.persistence.entity.QueryPresetEntity;
import com.eaio.audit.infrastructure.persistence.mapper.QueryPresetMapper;
import com.eaio.common.id.IdGenerator;
import java.time.Instant;
import java.util.Set;
import java.util.concurrent.ConcurrentHashMap;
import org.springframework.boot.autoconfigure.condition.ConditionalOnProperty;
import org.springframework.stereotype.Component;

@Component
@ConditionalOnProperty(name = "spring.datasource.url")
public class ChainFreezeRegistry {
    public static final String FREEZE_PREFIX = "CHAIN_FREEZE:";

    private final Set<String> frozen = ConcurrentHashMap.newKeySet();
    private final QueryPresetMapper presetMapper;
    private final IdGenerator idGenerator;

    public ChainFreezeRegistry(QueryPresetMapper presetMapper, IdGenerator idGenerator) {
        this.presetMapper = presetMapper;
        this.idGenerator = idGenerator;
    }

    public boolean isFrozen(String chainKey) {
        if (frozen.contains(chainKey)) {
            return true;
        }
        long count = presetMapper.selectCount(
                new QueryWrapper<QueryPresetEntity>().eq("preset_code", FREEZE_PREFIX + chainKey));
        if (count > 0) {
            frozen.add(chainKey);
            return true;
        }
        return false;
    }

    public void freeze(String chainKey, long mismatchSeq, Long rootId, String reason) {
        frozen.add(chainKey);
        String code = FREEZE_PREFIX + chainKey;
        if (presetMapper.selectCount(new QueryWrapper<QueryPresetEntity>().eq("preset_code", code)) > 0) {
            return;
        }
        Instant now = Instant.now();
        QueryPresetEntity preset = new QueryPresetEntity();
        preset.setId(idGenerator.nextId());
        preset.setPresetCode(code);
        preset.setPresetName("哈希链冻结-" + chainKey);
        preset.setPresetType("SYSTEM");
        preset.setPresetJson("{\"chainKey\":\"" + chainKey + "\",\"mismatchSeq\":" + mismatchSeq
                + ",\"rootId\":" + (rootId == null ? "null" : rootId) + ",\"frozenAt\":\"" + now + "\"}");
        preset.setOwnerUserId(0L);
        preset.setOrgId(0L);
        preset.setShared(false);
        preset.setSortOrder(0);
        preset.setCreatedAt(now);
        preset.setCreatedBy(0L);
        preset.setUpdatedAt(now);
        preset.setUpdatedBy(0L);
        preset.setVersion(0);
        preset.setDeleted(false);
        presetMapper.insert(preset);
    }

    public void unfreeze(String chainKey) {
        frozen.remove(chainKey);
        presetMapper.delete(new QueryWrapper<QueryPresetEntity>()
                .eq("preset_code", FREEZE_PREFIX + chainKey));
    }
}
