package com.eaio.approval.application.outbox;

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
public class ApprovalOutboxLocker {

    public static final String LOCK_NAME = "approval:outbox:publish";
    static final String TABLE = "eaio_platform.shedlock";
    static final Duration LOCK_AT_MOST_FOR = Duration.ofSeconds(50);

    private static final Logger log = LoggerFactory.getLogger(ApprovalOutboxLocker.class);

    private final LockProvider provider;

    public ApprovalOutboxLocker(ObjectProvider<DataSource> dataSources) {
        DataSource dataSource = dataSources.getIfAvailable();
        if (dataSource == null) {
            this.provider = null;
            log.warn("未配置 DataSource：审批发件箱发布锁不可用");
        } else {
            this.provider = new JdbcTemplateLockProvider(
                    JdbcTemplateLockProvider.Configuration.builder()
                            .withJdbcTemplate(new JdbcTemplate(dataSource))
                            .withTableName(TABLE)
                            .usingDbTime()
                            .build());
        }
    }

    public Optional<LockHandle> tryLock() {
        if (provider == null) {
            return Optional.empty();
        }
        try {
            LockConfiguration configuration = new LockConfiguration(Instant.now(), LOCK_NAME,
                    LOCK_AT_MOST_FOR, Duration.ZERO);
            return provider.lock(configuration).map(ShedLockHandle::new);
        } catch (RuntimeException ex) {
            log.warn("审批发件箱取锁失败: {}", ex.getMessage());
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
                log.warn("释放审批发件箱发布锁失败: {}", ex.getMessage());
            }
        }
    }
}
