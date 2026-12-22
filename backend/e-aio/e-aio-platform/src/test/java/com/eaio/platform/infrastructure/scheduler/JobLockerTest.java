package com.eaio.platform.infrastructure.scheduler;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.Mockito.mock;

import java.time.Duration;

import javax.sql.DataSource;

import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.support.DefaultListableBeanFactory;

class JobLockerTest {

    @Test
    @DisplayName("没有 DataSource：available() = false，试锁恒返回空（调度整体停用，不降级成进程内锁）")
    void withoutDataSourceLockIsUnavailable() {
        DefaultListableBeanFactory factory = new DefaultListableBeanFactory();
        JobLocker locker = new JobLocker(factory.getBeanProvider(DataSource.class));

        assertThat(locker.available()).isFalse();
        assertThat(locker.tryLock("it-lock", Duration.ofSeconds(10)))
                .as("拿不到锁就返回空——调用方（调度/手动触发）据此跳过或报 20021")
                .isEmpty();
    }

    @Test
    @DisplayName("有 DataSource：锁可用（构造期不连库：provider 只在真取锁时才发 SQL）")
    void withDataSourceLockIsAvailable() {
        DefaultListableBeanFactory factory = new DefaultListableBeanFactory();
        factory.registerSingleton("dataSource", mock(DataSource.class));
        JobLocker locker = new JobLocker(factory.getBeanProvider(DataSource.class));

        assertThat(locker.available()).isTrue();
        assertThat(JobLocker.TABLE).as("锁表名逐字对齐 4.3.11（禁止加列改名）")
                .isEqualTo("eaio_platform.shedlock");
    }
}
