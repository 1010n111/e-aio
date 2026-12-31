package com.eaio.app.redis;

import java.time.Duration;
import java.util.function.Supplier;

import com.eaio.common.json.JsonUtils;
import com.eaio.common.redis.RedisKit;
import com.eaio.common.redis.RedisUnavailableException;
import org.springframework.data.redis.core.StringRedisTemplate;

public class SpringRedisKit implements RedisKit {

    private final StringRedisTemplate redis;
    private final Duration defaultTtl;

    public SpringRedisKit(StringRedisTemplate redis, Duration defaultTtl) {
        this.redis = redis;
        this.defaultTtl = defaultTtl;
    }

    @Override
    public void set(String key, Object value) {
        set(key, value, defaultTtl);
    }

    @Override
    public void set(String key, Object value, Duration ttl) {
        String encoded = encode(value);
        if (ttl == null) {
            command(key, () -> redis.opsForValue().set(key, encoded));
            return;
        }
        command(key, () -> redis.opsForValue().set(key, encoded, ttl));
    }

    @Override
    public <T> T get(String key, Class<T> clazz) {
        return decode(command(key, () -> redis.opsForValue().get(key)), clazz);
    }

    @Override
    public String getAndDelete(String key) {
        return command(key, () -> redis.opsForValue().getAndDelete(key));
    }

    @Override
    public void delete(String key) {
        command(key, () -> redis.delete(key));
    }

    @Override
    public boolean expire(String key, Duration ttl) {
        return requireDecision(key, "expire", command(key, () -> redis.expire(key, ttl)));
    }

    @Override
    public boolean setIfAbsent(String key, Object value, Duration ttl) {
        if (ttl == null || ttl.isZero() || ttl.isNegative()) {
            throw new IllegalArgumentException("setIfAbsent 的 ttl 必须是正数（无 TTL 的占位会永久挡住后续请求）：key=" + key);
        }
        String encoded = encode(value);
        return requireDecision(key, "setIfAbsent", command(key, () -> redis.opsForValue().setIfAbsent(key, encoded, ttl)));
    }

    @Override
    public void push(String queue, Object message) {
        String encoded = encode(message);
        command(queue, () -> redis.opsForList().rightPush(queue, encoded));
    }

    @Override
    public <T> T poll(String queue, Class<T> clazz, Duration timeout) {
        return decode(command(queue, () -> redis.opsForList().leftPop(queue, timeout)), clazz);
    }

    private static String encode(Object value) {
        return value instanceof String text ? text : JsonUtils.toJson(value);
    }

    private static <T> T decode(String raw, Class<T> clazz) {
        if (raw == null) {
            return null;
        }
        return clazz == String.class ? clazz.cast(raw) : JsonUtils.fromJson(raw, clazz);
    }

    private static boolean requireDecision(String key, String operation, Boolean result) {
        if (result == null) {
            throw new RedisUnavailableException("Redis " + operation + " 未返回结果：key=" + key);
        }
        return result;
    }

    private static <T> T command(String key, Supplier<T> command) {
        try {
            return command.get();
        } catch (RuntimeException e) {
            throw wrap(key, e);
        }
    }

    private static void command(String key, Runnable command) {
        command(key, () -> {
            command.run();
            return null;
        });
    }

    private static RuntimeException wrap(String key, RuntimeException cause) {
        if (cause instanceof RedisUnavailableException unavailable) {
            return unavailable;
        }
        return new RedisUnavailableException("Redis 命令失败：key=" + key, cause);
    }
}
