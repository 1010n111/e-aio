package com.eaio.platform.infrastructure.cache;

import java.nio.charset.StandardCharsets;

import com.eaio.common.json.JsonUtils;
import com.eaio.platform.api.CacheKey;
import com.eaio.platform.api.CacheRegion;
import com.eaio.platform.application.cache.CacheManager;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.core.env.Environment;
import org.springframework.data.redis.connection.Message;
import org.springframework.data.redis.connection.MessageListener;
import org.springframework.stereotype.Component;

@Component
public class CacheInvalidationSubscriber implements MessageListener {

    private static final Logger log = LoggerFactory.getLogger(CacheInvalidationSubscriber.class);

    private final CacheManager cache;

    private final String env;

    public CacheInvalidationSubscriber(CacheManager cache, Environment environment) {
        this.cache = cache;
        this.env = CacheEnv.of(environment);
    }

    @Override
    public void onMessage(Message message, byte[] pattern) {
        try {
            handle(message);
        } catch (RuntimeException e) {
            log.warn("缓存失效广播处理失败，已忽略本条（订阅回调绝不能抛出去）：{}", e.getMessage());
        }
    }

    private void handle(Message message) {
        String body = new String(message.getBody(), StandardCharsets.UTF_8);
        CacheInvalidationPublisher.Payload payload;
        try {
            payload = JsonUtils.fromJson(body, CacheInvalidationPublisher.Payload.class);
        } catch (RuntimeException e) {
            log.warn("缓存失效广播载荷无法解析，忽略本条：{}", e.getMessage());
            return;
        }
        if (payload == null || !env.equals(payload.env())) {
            log.debug("忽略其他环境的失效广播：env={}", payload == null ? null : payload.env());
            return;
        }
        CacheRegion region = CacheRegion.of(payload.region()).orElse(null);
        if (region == null) {
            log.debug("忽略未登记区域的失效广播：region={}", payload.region());
            return;
        }
        if (payload.keyPrefix() != null && !payload.keyPrefix().isBlank()) {
            cache.clearLocalByPrefix(region, payload.keyPrefix());
            return;
        }
        if (payload.key() == null || payload.key().isBlank()) {
            cache.clearLocalByPrefix(region, "");
            return;
        }
        cache.clearLocal(new CacheKey(region, payload.key()));
        log.debug("已按广播清理本机 L1：region={}，key={}", region.code(), payload.key());
    }
}
