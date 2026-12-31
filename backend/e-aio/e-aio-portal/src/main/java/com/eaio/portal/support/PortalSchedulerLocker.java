package com.eaio.portal.support;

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
import org.springframework.boot.autoconfigure.condition.ConditionalOnProperty;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.stereotype.Component;

@Component
@ConditionalOnProperty(name = "spring.datasource.url")
public class PortalSchedulerLocker {

    static final String TABLE = "eaio_platform.shedlock";

    private static final Logger log = LoggerFactory.getLogger(PortalSchedulerLocker.class);

    private final LockProvider provider;

    public PortalSchedulerLocker(DataSource dataSource) {
        this.provider = new JdbcTemplateLockProvider(
                JdbcTemplateLockProvider.Configuration.builder()
                        .withJdbcTemplate(new JdbcTemplate(dataSource))
                        .withTableName(TABLE)
                        .usingDbTime()
                        .build());
    }

    public Optional<LockHandle> tryLock(String lockName, Duration atMostFor) {
        try {
            LockConfiguration configuration = new LockConfiguration(Instant.now(), lockName, atMostFor, Duration.ZERO);
            return provider.lock(configuration).map(ShedLockHandle::new);
        } catch (RuntimeException ex) {
            log.warn("门户调度取锁失败({}): {}", lockName, ex.getMessage());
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
                log.warn("释放门户调度锁失败: {}", ex.getMessage());
            }
        }
    }
}
