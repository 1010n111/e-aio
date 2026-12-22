package com.eaio.platform.application.file;

import com.eaio.platform.application.param.ParamResolver;
import com.eaio.platform.domain.param.ParamContext;
import org.springframework.stereotype.Component;

@Component
public class FileParams {

    public static final String ORPHAN_RETAIN_DAYS = "platform.file.orphan-retain-days";

    public static final String PURGE_DAYS = "platform.file.purge-days";
    public static final String SESSION_TTL_HOURS = "platform.file.session-ttl-hours";
    public static final String SESSION_RETAIN_DAYS = "platform.file.session-retain-days";

    public static final String DEFAULT_LOCAL_ROOT = "${user.home}/.eaio/files";

    public static final String PERMISSION_DOWNLOAD = "platform:file:download";

    private static final int DEFAULT_ORPHAN_RETAIN_DAYS = 7;
    private static final int DEFAULT_PURGE_DAYS = 30;
    private static final int DEFAULT_SESSION_TTL_HOURS = 24;
    private static final int DEFAULT_SESSION_RETAIN_DAYS = 7;

    private final ParamResolver params;

    public FileParams(ParamResolver params) {
        this.params = params;
    }

    public int orphanRetainDays() {
        return intValue(ORPHAN_RETAIN_DAYS, DEFAULT_ORPHAN_RETAIN_DAYS);
    }

    public int purgeDays() {
        return intValue(PURGE_DAYS, DEFAULT_PURGE_DAYS);
    }

    public int sessionTtlHours() {
        return intValue(SESSION_TTL_HOURS, DEFAULT_SESSION_TTL_HOURS);
    }

    public int sessionRetainDays() {
        return intValue(SESSION_RETAIN_DAYS, DEFAULT_SESSION_RETAIN_DAYS);
    }

    private int intValue(String key, int defaultValue) {
        String raw = params.resolveOrDefault(key, String.valueOf(defaultValue), ParamContext.systemOnly()).value();
        try {
            int parsed = Integer.parseInt(raw == null ? "" : raw.trim());
            return parsed > 0 ? parsed : defaultValue;
        } catch (NumberFormatException e) {
            return defaultValue;
        }
    }
}
