package com.eaio.common.redis;

import java.time.Duration;

public interface RedisKit {

    void set(String key, Object value);

    void set(String key, Object value, Duration ttl);

    <T> T get(String key, Class<T> clazz);

    String getAndDelete(String key);

    void delete(String key);

    boolean expire(String key, Duration ttl);

    boolean setIfAbsent(String key, Object value, Duration ttl);

    void push(String queue, Object message);

    <T> T poll(String queue, Class<T> clazz, Duration timeout);
}
