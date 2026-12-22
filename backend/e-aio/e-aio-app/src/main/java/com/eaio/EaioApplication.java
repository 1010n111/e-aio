package com.eaio;

import com.eaio.app.config.ModuleFlywayConfig;
import org.springframework.boot.SpringApplication;
import org.springframework.boot.autoconfigure.SpringBootApplication;
import org.springframework.scheduling.annotation.EnableScheduling;
import org.springframework.boot.flyway.autoconfigure.FlywayAutoConfiguration;

@SpringBootApplication(exclude = FlywayAutoConfiguration.class)
@EnableScheduling
public class EaioApplication {

    public static void main(String[] args) {
        SpringApplication.run(EaioApplication.class, args);
    }
}
