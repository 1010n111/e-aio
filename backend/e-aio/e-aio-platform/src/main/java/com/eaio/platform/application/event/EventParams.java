package com.eaio.platform.application.event;

import com.eaio.platform.application.param.ParamResolver;
import com.eaio.platform.domain.param.ParamContext;
import org.springframework.stereotype.Component;

@Component
public class EventParams {

    public static final String RETRY_MAX = "platform.event.retry-max";

    public static final String RETRY_BACKOFF_SECONDS = "platform.event.retry-backoff-seconds";

    public static final String DELIVERY_RETAIN_DAYS = "platform.event.delivery-retain-days";

    private static final int DEFAULT_RETRY_MAX = 5;
    private static final int DEFAULT_BACKOFF_SECONDS = 30;
    private static final int DEFAULT_RETAIN_DAYS = 7;

    private final ParamResolver params;

    public EventParams(ParamResolver params) {
        this.params = params;
    }

    public int retryMax() {
        return intValue(RETRY_MAX, DEFAULT_RETRY_MAX);
    }

    public int backoffSeconds() {
        return intValue(RETRY_BACKOFF_SECONDS, DEFAULT_BACKOFF_SECONDS);
    }

    public int retainDays() {
        return intValue(DELIVERY_RETAIN_DAYS, DEFAULT_RETAIN_DAYS);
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
