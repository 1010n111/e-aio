package com.eaio.platform.infrastructure.cache;

import static org.assertj.core.api.Assertions.assertThat;

import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.springframework.mock.env.MockEnvironment;

class RedisPresenceTest {

    @Test
    @DisplayName("host 或 port 任一存在即视为已配 Redis；都没配则不建订阅容器")
    void configuredWhenHostOrPortPresent() {
        assertThat(RedisPresence.isConfigured(new MockEnvironment().withProperty("spring.data.redis.host", "h")))
                .as("只配 host").isTrue();
        assertThat(RedisPresence.isConfigured(new MockEnvironment().withProperty("spring.data.redis.port", "6379")))
                .as("只配 port").isTrue();
        assertThat(RedisPresence.isConfigured(new MockEnvironment())).as("都没配").isFalse();
    }
}
