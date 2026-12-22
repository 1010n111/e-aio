package com.eaio;

import static org.assertj.core.api.Assertions.assertThat;

import org.flowable.engine.ProcessEngine;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.context.ApplicationContext;
import org.springframework.test.context.ActiveProfiles;

@SpringBootTest
@ActiveProfiles("test")
class EaioApplicationTest {

    @Autowired
    private ApplicationContext context;

    @Test
    @DisplayName("上下文可加载：唯一启动类 + 默认 profile 无需外部依赖")
    void contextLoads() {
        assertThat(context.getBeanProvider(ProcessEngine.class).getIfAvailable()).isNull();
    }
}
