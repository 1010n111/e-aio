package com.eaio.audit.infrastructure.scheduler;

import java.time.Duration;
import java.time.Instant;
import java.util.Optional;

import javax.sql.DataSource;

import net.javacrumbs.shedlock.core.LockConfiguration;
import net.javacrumbs.shedlock.core.LockProvider;
import net.javacrumbs.shedlock.core.SimpleLock;
import net.javacrumbs.shedlock.provider.jdbctemplate.JdbcTemplateLockProvider;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.beans.factory.ObjectProvider;
import org.springframework.boot.autoconfigure.condition.ConditionalOnProperty;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.stereotype.Component;

@Component
@ConditionalOnProperty(name = "spring.datasource.url")
public class AuditSchedulerLocker {

    public static final String TABLE = "eaio_platform.shedlock";
    public static final String CHAIN_MAINTENANCE_LOCK = "audit:chain:maintenance";
    public static final String ARCHIVE_LOCK = "audit:archive";
    public static final String ALERT_ESCALATE_LOCK = "audit:alert:escalate";

    private static final Logger log = LoggerFactory.getLogger(AuditSchedulerLocker.class);

    private final LockProvider provider;

    public AuditSchedulerLocker(ObjectProvider<DataSource> dataSources) {
        DataSource dataSource = dataSources.getIfAvailable();
        if (dataSource == null) {
            this.provider = null;
            log.warn("未配置 DataSource：audit 调度锁不可用");
        } else {
            this.provider = new JdbcTemplateLockProvider(
                    JdbcTemplateLockProvider.Configuration.builder()
                            .withJdbcTemplate(new JdbcTemplate(dataSource))
                            .withTableName(TABLE)
                            .usingDbTime()
                            .build());
        }
    }

    public Optional<LockHandle> tryLock(String lockName, Duration atMostFor) {
        if (provider == null) {
            return Optional.empty();
        }
        try {
            LockConfiguration configuration = new LockConfiguration(Instant.now(), lockName, atMostFor, Duration.ZERO);
            return provider.lock(configuration).map(ShedLockHandle::new);
        } catch (RuntimeException ex) {
            log.warn("audit 调度取锁失败({}): {}", lockName, ex.getMessage());
            return Optional.empty();
        }
    }

    public interface LockHandle {

        void release();
    }

    private static final class ShedLockHandle implements LockHandle {

        private final SimpleLock lock;

        private ShedLockHandle(SimpleLock lock) {
            this.lock = lock;
        }

        @Override
        public void release() {
            try {
                lock.unlock();
            } catch (RuntimeException ex) {
                log.warn("释放 audit 调度锁失败: {}", ex.getMessage());
            }
        }
    }
}
