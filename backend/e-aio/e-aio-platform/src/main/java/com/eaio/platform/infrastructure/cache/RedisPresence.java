package com.eaio.platform.infrastructure.cache;

import org.springframework.core.env.Environment;

final class RedisPresence {

    private RedisPresence() {
    }

    static boolean isConfigured(Environment environment) {
        return environment.containsProperty("spring.data.redis.host")
                || environment.containsProperty("spring.data.redis.port");
    }
}
