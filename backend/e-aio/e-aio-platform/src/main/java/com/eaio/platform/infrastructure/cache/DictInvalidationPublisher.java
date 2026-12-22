package com.eaio.platform.infrastructure.cache;

import com.eaio.common.json.JsonUtils;
import com.eaio.common.redis.RedisKeys;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.beans.factory.ObjectProvider;
import org.springframework.core.env.Environment;
import org.springframework.data.redis.core.StringRedisTemplate;
import org.springframework.stereotype.Component;

@Component
public class DictInvalidationPublisher {

    static final String REGION_DICT = "dict";

    private static final Logger log = LoggerFactory.getLogger(DictInvalidationPublisher.class);

    private final ObjectProvider<StringRedisTemplate> redisTemplates;
    private final String env;

    public DictInvalidationPublisher(ObjectProvider<StringRedisTemplate> redisTemplates, Environment environment) {
        this.redisTemplates = redisTemplates;
        this.env = CacheEnv.of(environment);
    }

    public void publish(String typeCode) {
        StringRedisTemplate template = redisTemplates.getIfAvailable();
        if (template == null) {
            log.warn("未配置 Redis，字典失效无法跨实例广播（其他实例最长 60s 后由 L1 TTL 兜底）：typeCode={}", typeCode);
            return;
        }
        try {
            template.convertAndSend(channel(), JsonUtils.toJson(new Payload(env, REGION_DICT, typeCode)));
        } catch (RuntimeException e) {
            log.warn("字典失效广播失败（其他实例最长 60s 后由 L1 TTL 兜底）：typeCode={}，原因：{}",
                    typeCode, e.getMessage());
        }
    }

    public String channel() {
        return RedisKeys.of(env, "platform", "ch", "invalidation");
    }

    public record Payload(String env, String region, String key) {
    }
}
