package com.eaio.platform.application.dict;

import com.eaio.common.exception.BusinessException;
import com.eaio.platform.api.PlatformErrorCode;
import com.eaio.platform.application.cache.CacheManager;
import com.eaio.platform.domain.dict.DictItem;
import com.eaio.platform.domain.dict.DictStatus;
import com.eaio.platform.domain.dict.DictType;
import com.eaio.platform.infrastructure.cache.DictL2Cache;
import com.eaio.platform.infrastructure.persistence.DictStore;
import com.github.benmanes.caffeine.cache.Cache;
import com.github.benmanes.caffeine.cache.Caffeine;
import java.time.Duration;
import java.util.List;
import java.util.Optional;
import java.util.concurrent.atomic.AtomicLong;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.core.env.Environment;
import org.springframework.stereotype.Component;

@Component
public class DictResolver {

  private static final Logger log = LoggerFactory.getLogger(DictResolver.class);

  private static final long L1_MAX_SIZE = 10_000L;

  private static final int HUGE_TYPE_THRESHOLD = 2000;

  private final DictStore store;
  private final DictL2Cache l2;
  private final Cache<String, List<DictItem>> l1;
  private final boolean l1Enabled;
  private final AtomicLong labelMisses = new AtomicLong();

  public DictResolver(DictStore store, DictL2Cache l2, Environment environment) {
    this.store = store;
    this.l2 = l2;
    this.l1Enabled = environment.getProperty("eaio.cache.local.enabled", Boolean.class, true);
    Duration l1Ttl =
        Duration.ofSeconds(environment.getProperty("eaio.dict.cache-ttl-seconds", Long.class, 60L));
    this.l1 = Caffeine.newBuilder().maximumSize(L1_MAX_SIZE).expireAfterWrite(l1Ttl).build();
  }

  public List<DictItem> items(String typeCode) {
    if (l1Enabled) {
      List<DictItem> hit = l1.getIfPresent(typeCode);
      if (hit != null) {
        return hit;
      }
    }
    Optional<List<DictItem>> cached = l2.get(typeCode);
    if (cached.isPresent()) {
      return cacheL1(typeCode, cached.get());
    }
    if (l2.isAbsent(typeCode)) {
      throw new BusinessException(
          PlatformErrorCode.DICT_TYPE_NOT_FOUND, "字典类型不存在（空值占位命中，3.6.1）：" + typeCode);
    }
    boolean owner = l2.tryLock(typeCode);
    if (!owner) {
      List<DictItem> rebuilt = l2.awaitValue(typeCode, CacheManager.LOCK_WAIT_MILLIS);
      if (!rebuilt.isEmpty()) {
        return cacheL1(typeCode, rebuilt);
      }
    }
    try {
      return load(typeCode);
    } finally {
      if (owner) {
        l2.unlock(typeCode);
      }
    }
  }

  private List<DictItem> load(String typeCode) {
    DictType type = store.rowByTypeCode(typeCode);
    if (type == null) {
      l2.markAbsent(typeCode);
      throw new BusinessException(PlatformErrorCode.DICT_TYPE_NOT_FOUND, "字典类型不存在：" + typeCode);
    }
    List<DictItem> items = store.itemsByTypeCode(typeCode);
    if (items.size() > HUGE_TYPE_THRESHOLD) {
      log.warn(
          "字典 {} 的项数异常大（{} > {}）：仍全量返回，但该字典应改为业务表（3.2.5）",
          typeCode,
          items.size(),
          HUGE_TYPE_THRESHOLD);
    }
    l2.put(typeCode, items);
    return cacheL1(typeCode, items);
  }

  public List<DictItem> enabledItems(String typeCode) {
    return items(typeCode).stream()
        .filter(item -> DictStatus.ENABLED.name().equals(item.getStatus()))
        .toList();
  }

  public String getLabel(String typeCode, String value) {
    if (value == null) {
      return null;
    }
    List<DictItem> items;
    try {
      items = items(typeCode);
    } catch (BusinessException e) {
      labelMisses.incrementAndGet();
      log.warn("字典 {} 不存在，getLabel 返回原值：value={}（3.2.1：标签解析不阻断渲染）", typeCode, value);
      return value;
    }
    for (DictItem item : items) {
      if (value.equals(item.getItemValue())) {
        return item.getItemLabel();
      }
    }
    log.warn(
        "字典 {} 中不存在值 {}，getLabel 返回原值（指标 platform.dict.label.miss 由监测票落地，3.2.5）", typeCode, value);
    labelMisses.incrementAndGet();
    return value;
  }

  public long labelMissCount() {
    return labelMisses.get();
  }

  public void invalidate(String typeCode) {
    if (typeCode == null || typeCode.isBlank()) {
      invalidateAll();
      return;
    }
    l1.invalidate(typeCode);
    l2.evict(typeCode);
    log.debug("字典缓存已失效：typeCode={}", typeCode);
  }

  public void invalidateAll() {
    l1.invalidateAll();
    l2.evictAll();
    log.info("字典缓存已全量失效（L1 + L2）");
  }

  private List<DictItem> cacheL1(String typeCode, List<DictItem> items) {
    if (l1Enabled) {
      l1.put(typeCode, items);
    }
    return items;
  }
}
