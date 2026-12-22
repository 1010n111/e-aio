package com.eaio.app.config;

import com.eaio.common.id.IdGenerator;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;
import org.springframework.core.env.Environment;

@Configuration(proxyBeanMethods = false)
public class IdGeneratorConfig {

    @Bean
    IdGenerator idGenerator(Environment environment) {
        long workerId = environment.getProperty("eaio.id.worker-id", Long.class, 1L);
        return new IdGenerator(workerId);
    }
}
