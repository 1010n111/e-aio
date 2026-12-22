package com.eaio.app.config;

import java.util.List;

public record MigrationRunner(List<Outcome> outcomes) {

    public MigrationRunner {
        outcomes = List.copyOf(outcomes);
    }

    public record Outcome(String module, String schema, int migrationsExecuted, String targetVersion) {
    }
}
