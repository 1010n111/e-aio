package com.eaio.workflow.infrastructure.flowable;

import javax.sql.DataSource;

import org.flowable.engine.ProcessEngine;
import org.flowable.spring.SpringProcessEngineConfiguration;
import org.springframework.boot.autoconfigure.condition.ConditionalOnProperty;
import org.springframework.context.ApplicationContext;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;
import org.springframework.context.annotation.DependsOn;
import org.springframework.transaction.PlatformTransactionManager;

/**
 * Flowable 内嵌引擎装配（P1 workflow+approval 册 2.4.1 / 4.2）。
 *
 * <p>引擎表由 Flyway 建在 {@code eaio_workflow}，因此引擎自身禁止自动建表与自动升级；
 * 引擎与业务共用一个 DataSource 和事务管理器，流程动作与业务写在同一本地事务。
 */
@Configuration(proxyBeanMethods = false)
@ConditionalOnProperty(name = "spring.datasource.url")
public class FlowableEngineConfig {

    @Bean(destroyMethod = "close")
    @DependsOn("moduleMigrationRunner")
    @ConditionalOnProperty(prefix = "eaio.flyway", name = "enabled", havingValue = "true", matchIfMissing = true)
    ProcessEngine workflowProcessEngine(DataSource dataSource, PlatformTransactionManager transactionManager,
            ApplicationContext applicationContext) {
        SpringProcessEngineConfiguration configuration = new SpringProcessEngineConfiguration();
        configuration.setEngineName("eaio-workflow");
        configuration.setDataSource(dataSource);
        configuration.setTransactionManager(transactionManager);
        configuration.setApplicationContext(applicationContext);
        configuration.setDatabaseType("postgres");
        configuration.setDatabaseSchemaUpdate("false");
        configuration.setDatabaseTablePrefix("eaio_workflow.");
        configuration.setTablePrefixIsSchema(true);
        configuration.setDisableIdmEngine(true);
        configuration.setDisableEventRegistry(true);
        configuration.setAsyncExecutorActivate(false);
        return configuration.buildProcessEngine();
    }
}
