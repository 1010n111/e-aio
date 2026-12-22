package com.eaio.platform.infrastructure.scheduler;

import java.time.Duration;
import java.time.Instant;
import java.util.Optional;

import javax.sql.DataSource;

import com.eaio.platform.domain.job.JobLockHandle;
import net.javacrumbs.shedlock.core.LockConfiguration;
import net.javacrumbs.shedlock.core.LockProvider;
import net.javacrumbs.shedlock.core.SimpleLock;
import net.javacrumbs.shedlock.provider.jdbctemplate.JdbcTemplateLockProvider;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.beans.factory.ObjectProvider;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.stereotype.Component;

@Component
public class JobLocker {

    public static final String TABLE = "eaio_platform.shedlock";

    private static final Logger log = LoggerFactory.getLogger(JobLocker.class);

    private final LockProvider provider;

    public JobLocker(ObjectProvider<DataSource> dataSources) {
        DataSource dataSource = dataSources.getIfAvailable();
        this.provider = dataSource == null ? null : new JdbcTemplateLockProvider(
                JdbcTemplateLockProvider.Configuration.builder()
                        .withJdbcTemplate(new JdbcTemplate(dataSource))
                        .withTableName(TABLE)
                        .usingDbTime()
                        .build());
        if (this.provider == null) {
            log.warn("未配置 DataSource：任务分布式锁不可用，定时任务整体不调度（无库也能启动的既定口径）");
        } else {
            log.info("任务分布式锁就绪：表={} provider=ShedLock JdbcTemplateLockProvider（usingDbTime）", TABLE);
        }
    }

    public boolean available() {
        return provider != null;
    }

    public Optional<JobLockHandle> tryLock(String name, Duration lockAtMostFor) {
        if (provider == null) {
            return Optional.empty();
        }
        try {
            LockConfiguration configuration = new LockConfiguration(Instant.now(), name, lockAtMostFor, Duration.ZERO);
            return provider.lock(configuration).map(ShedLockHandle::new);
        } catch (RuntimeException e) {
            log.warn("取锁失败（按未取到处理，下一轮重试）：name={} 原因={}", name, e.getMessage());
            return Optional.empty();
        }
    }

    private static final class ShedLockHandle implements JobLockHandle {

        private final SimpleLock lock;

        private ShedLockHandle(SimpleLock lock) {
            this.lock = lock;
        }

        @Override
        public void release() {
            try {
                lock.unlock();
            } catch (RuntimeException e) {
                log.warn("释放任务锁失败（锁到期会自然失效）：{}", e.getMessage());
            }
        }
    }
}
