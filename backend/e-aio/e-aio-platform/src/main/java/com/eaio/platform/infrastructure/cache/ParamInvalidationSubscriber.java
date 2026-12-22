package com.eaio.platform.infrastructure.cache;

import java.nio.charset.StandardCharsets;

import com.eaio.common.json.JsonUtils;
import com.eaio.platform.application.param.ParamResolver;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.core.env.Environment;
import org.springframework.data.redis.connection.Message;
import org.springframework.data.redis.connection.MessageListener;
import org.springframework.stereotype.Component;

@Component
public class ParamInvalidationSubscriber implements MessageListener {

    private static final Logger log = LoggerFactory.getLogger(ParamInvalidationSubscriber.class);

    private final ParamResolver resolver;
    private final String env;

    public ParamInvalidationSubscriber(ParamResolver resolver, Environment environment) {
        this.resolver = resolver;
        this.env = CacheEnv.of(environment);
    }

    @Override
    public void onMessage(Message message, byte[] pattern) {
        try {
            handle(message);
        } catch (RuntimeException e) {
            log.warn("参数失效广播处理失败，已忽略本条（订阅回调绝不能抛出去：回调挂掉会让所有实例的失效都失灵）：{}",
                    e.getMessage());
        }
    }

    private void handle(Message message) {
        String body = new String(message.getBody(), StandardCharsets.UTF_8);
        ParamInvalidationPublisher.Payload payload;
        try {
            payload = JsonUtils.fromJson(body, ParamInvalidationPublisher.Payload.class);
        } catch (RuntimeException e) {
            log.warn("参数失效广播载荷无法解析，忽略本条：{}", e.getMessage());
            return;
        }
        if (payload == null || !env.equals(payload.env())) {
            log.debug("忽略其他环境的失效广播：env={}", payload == null ? null : payload.env());
            return;
        }
        if (!ParamInvalidationPublisher.REGION_PARAM.equals(payload.region())) {
            log.debug("忽略非 param 区的失效广播：region={}", payload.region());
            return;
        }
        if (payload.key() == null || payload.key().isBlank()) {
            resolver.invalidateAll();
        } else {
            resolver.invalidate(payload.key());
        }
    }
}
