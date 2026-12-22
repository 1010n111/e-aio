package com.eaio.platform.application.job;

import com.eaio.platform.application.param.ParamResolver;
import com.eaio.platform.domain.param.ParamContext;
import org.springframework.stereotype.Component;

@Component
public class JobParams {

    public static final String LOG_RETAIN_DAYS = "platform.job.log-retain-days";

    public static final String RETRY_BATCH_SIZE = "platform.job.retry-batch-size";

    private static final int DEFAULT_LOG_RETAIN_DAYS = 90;
    private static final int DEFAULT_RETRY_BATCH_SIZE = 100;

    private final ParamResolver params;

    public JobParams(ParamResolver params) {
        this.params = params;
    }

    public int logRetainDays() {
        return intValue(LOG_RETAIN_DAYS, DEFAULT_LOG_RETAIN_DAYS);
    }

    public int retryBatchSize() {
        return intValue(RETRY_BATCH_SIZE, DEFAULT_RETRY_BATCH_SIZE);
    }

    public int schedulerPoolSize() {
        return intValue("platform.scheduler.pool-size", 4);
    }

    private int intValue(String key, int defaultValue) {
        String raw = params.resolveOrDefault(key, String.valueOf(defaultValue), ParamContext.systemOnly()).value();
        try {
            int parsed = Integer.parseInt(raw.trim());
            return parsed > 0 ? parsed : defaultValue;
        } catch (NumberFormatException e) {
            return defaultValue;
        }
    }
}
