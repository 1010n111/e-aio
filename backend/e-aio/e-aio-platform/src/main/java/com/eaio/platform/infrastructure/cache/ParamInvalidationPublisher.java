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
public class ParamInvalidationPublisher {

    static final String REGION_PARAM = "param";

    private static final Logger log = LoggerFactory.getLogger(ParamInvalidationPublisher.class);

    private final ObjectProvider<StringRedisTemplate> redisTemplates;
    private final String env;

    public ParamInvalidationPublisher(ObjectProvider<StringRedisTemplate> redisTemplates, Environment environment) {
        this.redisTemplates = redisTemplates;
        this.env = CacheEnv.of(environment);
    }

    public void publish(String key) {
        StringRedisTemplate template = redisTemplates.getIfAvailable();
        if (template == null) {
            log.warn("未配置 Redis，参数失效无法跨实例广播（其他实例最长 60s 后由 L1 TTL 兜底）：key={}", key);
            return;
        }
        try {
            template.convertAndSend(channel(), JsonUtils.toJson(new Payload(env, REGION_PARAM, key)));
        } catch (RuntimeException e) {
            log.warn("参数失效广播失败（其他实例最长 60s 后由 L1 TTL 兜底）：key={}，原因：{}", key, e.getMessage());
        }
    }

    public String channel() {
        return RedisKeys.of(env, "platform", "ch", "invalidation");
    }

    public record Payload(String env, String region, String key) {
    }
}
