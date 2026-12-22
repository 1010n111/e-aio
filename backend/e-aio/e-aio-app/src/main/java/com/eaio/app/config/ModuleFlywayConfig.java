package com.eaio.app.config;

import org.flywaydb.core.Flyway;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.beans.factory.ObjectProvider;
import org.springframework.boot.autoconfigure.condition.ConditionalOnProperty;
import org.springframework.boot.context.properties.EnableConfigurationProperties;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;
import org.springframework.core.env.Environment;

import javax.sql.DataSource;
import java.util.ArrayList;
import java.util.List;
import java.util.Map;

@Configuration(proxyBeanMethods = false)
@EnableConfigurationProperties(ModuleFlywayProperties.class)
@ConditionalOnProperty(prefix = "eaio.flyway", name = "enabled", havingValue = "true", matchIfMissing = true)
public class ModuleFlywayConfig {

    private static final Logger log = LoggerFactory.getLogger(ModuleFlywayConfig.class);

    @Bean
    ModuleInstances moduleInstances(ObjectProvider<DataSource> dataSourceProvider, ModuleFlywayProperties properties,
            Environment environment) {
        DataSource dataSource = dataSourceProvider.getIfAvailable();
        if (dataSource == null) {
            if (environment.containsProperty("spring.datasource.url")
                    || environment.containsProperty("spring.datasource.jdbc-url")) {
                throw new IllegalStateException("已配置 spring.datasource.url 但没有可用的 DataSource："
                        + "检查数据源自动配置是否被排除（见 application.yml），迁移不会静默跳过");
            }
            log.warn("未配置数据库（无 DataSource、无 spring.datasource.url）：迁移装配跳过，应用以无库模式启动");
            return null;
        }
        if (properties.modules().isEmpty()) {
            throw new IllegalStateException(
                    "eaio.flyway.modules 为空：至少登记一个模块（模块根包同名，见 P0 册附录 6.1），"
                            + "或显式设置 eaio.flyway.enabled=false 关闭迁移");
        }
        List<ModuleInstances.Module> modules = new ArrayList<>(properties.modules().size());
        for (String module : properties.modules()) {
            String schema = properties.schemaOf(module);
            Flyway flyway = Flyway.configure()
                    .dataSource(dataSource)
                    .locations(properties.locationOf(module))
                    .defaultSchema(schema)
                    .createSchemas(true)
                    .failOnMissingLocations(true)
                    .placeholders(Map.of(
                            "user.home", "${user.home}",
                            "jobCode", "${jobCode}",
                            "failCount", "${failCount}",
                            "ruleName", "${ruleName}",
                            "metricValue", "${metricValue}"))
                    .load();
            modules.add(new ModuleInstances.Module(module, schema, flyway));
        }
        return new ModuleInstances(List.copyOf(modules));
    }

    @Bean
    MigrationRunner moduleMigrationRunner(ObjectProvider<ModuleInstances> instancesProvider) {
        ModuleInstances instances = instancesProvider.getIfAvailable();
        if (instances == null) {
            return new MigrationRunner(List.of());
        }
        List<MigrationRunner.Outcome> outcomes = new ArrayList<>(instances.modules().size());
        for (ModuleInstances.Module module : instances.modules()) {
            var result = module.flyway().migrate();
            outcomes.add(new MigrationRunner.Outcome(module.name(), module.schema(),
                    result.migrationsExecuted, result.targetSchemaVersion));
            log.info("模块迁移完成：module={} schema={} 执行脚本数={} 目标版本={}",
                    module.name(), module.schema(), result.migrationsExecuted,
                    result.targetSchemaVersion == null ? "(无)" : result.targetSchemaVersion);
        }
        return new MigrationRunner(List.copyOf(outcomes));
    }
}
