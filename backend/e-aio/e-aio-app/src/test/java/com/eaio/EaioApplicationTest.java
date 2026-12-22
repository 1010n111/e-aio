package com.eaio;

import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.springframework.test.context.ActiveProfiles;
import org.springframework.boot.test.context.SpringBootTest;

@SpringBootTest
@ActiveProfiles("test")
class EaioApplicationTest {

    @Test
    @DisplayName("上下文可加载：唯一启动类 + 默认 profile 无需外部依赖")
    void contextLoads() {
    }
}

