package com.eaio.platform.infrastructure.cache;

import com.eaio.common.json.JsonUtils;
import com.eaio.common.redis.RedisKeys;
import com.eaio.platform.api.CacheRegion;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.beans.factory.ObjectProvider;
import org.springframework.core.env.Environment;
import org.springframework.data.redis.core.StringRedisTemplate;
import org.springframework.stereotype.Component;

@Component
public class CacheInvalidationPublisher {

    private static final Logger log = LoggerFactory.getLogger(CacheInvalidationPublisher.class);

    private final ObjectProvider<StringRedisTemplate> redisTemplates;

    private final String env;

    public CacheInvalidationPublisher(ObjectProvider<StringRedisTemplate> redisTemplates, Environment environment) {
        this.redisTemplates = redisTemplates;
        this.env = CacheEnv.of(environment);
    }

    public void publishKey(CacheRegion region, String key) {
        send(new Payload(env, region.code(), key, null));
    }

    public void publishPrefix(CacheRegion region, String keyPrefix) {
        send(new Payload(env, region.code(), keyPrefix, keyPrefix));
    }

    public String channel() {
        return RedisKeys.of(env, "platform", "ch", "invalidation");
    }

    public record Payload(String env, String region, String key, String keyPrefix) {
    }

    private void send(Payload payload) {
        StringRedisTemplate template = redisTemplates.getIfAvailable();
        if (template == null) {
            log.warn("未配置 Redis，缓存失效无法跨实例广播（其他实例最长由 L1 TTL 兜底）：region={}，key={}",
                    payload.region(), payload.key());
            return;
        }
        try {
            template.convertAndSend(channel(), JsonUtils.toJson(payload));
        } catch (RuntimeException e) {
            log.warn("缓存失效广播失败（其他实例最长由 L1 TTL 兜底）：region={}，key={}，原因：{}",
                    payload.region(), payload.key(), e.getMessage());
        }
    }
}
