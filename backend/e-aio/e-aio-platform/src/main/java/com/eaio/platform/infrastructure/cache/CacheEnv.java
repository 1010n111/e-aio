package com.eaio.platform.infrastructure.cache;

import com.eaio.common.redis.RedisKeys;
import org.springframework.core.env.Environment;

final class CacheEnv {

    private CacheEnv() {
    }

    static String of(Environment environment) {
        return RedisKeys.envOf(environment.getProperty("eaio.env"), environment.getActiveProfiles());
    }
}
