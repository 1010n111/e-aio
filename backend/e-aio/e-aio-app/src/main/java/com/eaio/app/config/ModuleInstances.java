package com.eaio.app.config;

import java.util.List;

import org.flywaydb.core.Flyway;

public record ModuleInstances(List<Module> modules) {

    public ModuleInstances {
        modules = List.copyOf(modules);
    }

    public record Module(String name, String schema, Flyway flyway) {
    }
}
