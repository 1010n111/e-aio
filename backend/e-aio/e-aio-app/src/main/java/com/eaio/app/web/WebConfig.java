package com.eaio.app.web;

import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.time.Duration;

import com.eaio.app.redis.SpringRedisKit;
import com.eaio.common.api.ErrorCode;
import com.eaio.common.api.IdempotencyStore;
import com.eaio.common.api.Result;
import com.eaio.common.json.JsonUtils;
import com.eaio.common.redis.RedisKeys;
import com.eaio.common.redis.RedisKit;
import jakarta.servlet.http.HttpServletResponse;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.slf4j.MDC;
import org.springframework.beans.factory.ObjectProvider;
import org.springframework.boot.web.servlet.FilterRegistrationBean;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;
import org.springframework.core.Ordered;
import org.springframework.core.env.Environment;
import org.springframework.data.redis.core.StringRedisTemplate;

@Configuration(proxyBeanMethods = false)
public class WebConfig {

    private static final Logger log = LoggerFactory.getLogger(WebConfig.class);

    @Bean
    FilterRegistrationBean<TraceIdFilter> traceIdFilter() {
        FilterRegistrationBean<TraceIdFilter> registration = new FilterRegistrationBean<>(new TraceIdFilter());
        registration.setOrder(Ordered.HIGHEST_PRECEDENCE);
        return registration;
    }

    @Bean
    FilterRegistrationBean<IdempotencyFilter> idempotencyFilter(IdempotencyStore store, Environment environment) {
        IdempotencyFilter filter = new IdempotencyFilter(store, environmentOf(environment), WebConfig::writeEnvelope);
        FilterRegistrationBean<IdempotencyFilter> registration = new FilterRegistrationBean<>(filter);
        registration.setOrder(Ordered.HIGHEST_PRECEDENCE + 20);
        return registration;
    }

    @Bean
    RedisKit redisKit(Environment environment, ObjectProvider<StringRedisTemplate> redisProvider) {
        StringRedisTemplate redis = redisProvider.getIfAvailable();
        if (!redisConfigured(environment) || redis == null) {
            return null;
        }
        log.info("Redis 已配置：注册 RedisKit（幂等占位与 L2 缓存共用；env={}）", environmentOf(environment));
        return new SpringRedisKit(redis, defaultTtl(environment));
    }

    @Bean
    IdempotencyStore idempotencyStore(ObjectProvider<RedisKit> redisKitProvider) {
        RedisKit redisKit = redisKitProvider.getIfAvailable();
        if (redisKit != null) {
            log.info("幂等占位使用 Redis（跨实例生效；Redis 不可用时 fail-closed 返回 10502）");
            return new RedisIdempotencyStore(redisKit);
        }
        log.warn("未配置 Redis：幂等占位退回内存实现，**仅单实例有效**，多实例部署必须配置 Redis");
        return new InMemoryIdempotencyStore();
    }

    private static boolean redisConfigured(Environment environment) {
        return environment.containsProperty("spring.data.redis.host")
                || environment.containsProperty("spring.data.redis.port");
    }

    private static Duration defaultTtl(Environment environment) {
        return Duration.ofSeconds(environment.getProperty("eaio.cache.redis.ttl-seconds", Long.class, 1800L));
    }

    private static String environmentOf(Environment environment) {
        return RedisKeys.envOf(environment.getProperty("eaio.env"), environment.getActiveProfiles());
    }

    static void writeEnvelope(HttpServletResponse response, ErrorCode errorCode) throws IOException {
        response.setStatus(HttpServletResponse.SC_OK);
        response.setContentType("application/json;charset=UTF-8");
        Result<Void> body = Result.fail(errorCode);
        body.setTraceId(MDC.get(TraceIdFilter.MDC_KEY));
        response.getOutputStream().write(JsonUtils.toJson(body).getBytes(StandardCharsets.UTF_8));
    }
}
