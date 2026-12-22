package com.eaio.platform.domain.job;

@FunctionalInterface
public interface JobLockHandle {

    void release();
}
