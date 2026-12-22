package com.eaio.app.config;

import java.util.List;

import org.springframework.boot.context.properties.ConfigurationProperties;

@ConfigurationProperties(prefix = "eaio.flyway")
public record ModuleFlywayProperties(boolean enabled, List<String> modules) {

    public ModuleFlywayProperties {
        modules = modules == null ? List.of() : List.copyOf(modules);
    }

    public String locationOf(String module) {
        return "classpath:db/migration/" + module;
    }

    public String schemaOf(String module) {
        return "eaio_" + module;
    }
}
