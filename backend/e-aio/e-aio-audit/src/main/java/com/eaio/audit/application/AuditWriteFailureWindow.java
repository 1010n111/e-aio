package com.eaio.audit.application;

import com.eaio.common.redis.RedisKeys;
import java.time.Duration;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.beans.factory.ObjectProvider;
import org.springframework.core.env.Environment;
import org.springframework.data.redis.core.StringRedisTemplate;
import org.springframework.stereotype.Component;

import jakarta.annotation.PostConstruct;
import jakarta.annotation.PreDestroy;

@Component
public class AuditWriteFailureWindow {

    public static final int WINDOW_MINUTES = 5;

    private static final Logger log = LoggerFactory.getLogger(AuditWriteFailureWindow.class);

    private final ObjectProvider<StringRedisTemplate> redisProvider;
    private final Environment environment;

    public AuditWriteFailureWindow(ObjectProvider<StringRedisTemplate> redisProvider, Environment environment) {
        this.redisProvider = redisProvider;
        this.environment = environment;
    }

    @PostConstruct
    void attach() {
        AlertMetrics.setRemoteWindow(this);
    }

    @PreDestroy
    void detach() {
        AlertMetrics.setRemoteWindow(null);
    }

    public void recordRedisWrite(boolean success) {
        StringRedisTemplate redis = redisOrNull();
        if (redis == null) {
            return;
        }
        try {
            String totalKey = windowKey(WINDOW_MINUTES, ":total");
            Long total = redis.opsForValue().increment(totalKey);
            if (total != null && total == 1L) {
                redis.expire(totalKey, Duration.ofMinutes(WINDOW_MINUTES + 1L));
            }
            if (!success) {
                String failKey = windowKey(WINDOW_MINUTES, ":fail");
                Long failures = redis.opsForValue().increment(failKey);
                if (failures != null && failures == 1L) {
                    redis.expire(failKey, Duration.ofMinutes(WINDOW_MINUTES + 1L));
                }
            }
        } catch (RuntimeException ex) {
            log.debug("审计写失败率 Redis 计数不可用，回退进程内窗口：{}", ex.getMessage());
        }
    }

    public Double redisFailureRate(int windowSeconds) {
        StringRedisTemplate redis = redisOrNull();
        if (redis == null) {
            return null;
        }
        int windowMinutes = Math.max(1, (int) Math.ceil(windowSeconds / 60.0d));
        try {
            String totalRaw = redis.opsForValue().get(windowKey(windowMinutes, ":total"));
            if (totalRaw == null || totalRaw.isBlank()) {
                return null;
            }
            long total = Long.parseLong(totalRaw);
            if (total <= 0L) {
                return null;
            }
            String failRaw = redis.opsForValue().get(windowKey(windowMinutes, ":fail"));
            long failures = failRaw == null || failRaw.isBlank() ? 0L : Long.parseLong(failRaw);
            return (double) failures / total;
        } catch (RuntimeException ex) {
            log.debug("审计写失败率 Redis 读取失败，回退进程内窗口：{}", ex.getMessage());
            return null;
        }
    }

    private StringRedisTemplate redisOrNull() {
        try {
            return redisProvider.getIfAvailable();
        } catch (RuntimeException ex) {
            log.debug("Redis 客户端不可用，回退进程内窗口：{}", ex.getMessage());
            return null;
        }
    }

    private String windowKey(int windowMinutes, String suffix) {
        String env = RedisKeys.envOf(environment.getProperty("eaio.env"), environment.getActiveProfiles());
        return RedisKeys.of(env, "audit", "metrics", "write", String.valueOf(windowMinutes)) + suffix;
    }
}
