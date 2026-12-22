package com.eaio.platform.api;

public record CacheKey(CacheRegion region, String key) {

    public static final int MAX_KEY_LENGTH = 256;

    public CacheKey {
        if (region == null) {
            throw new IllegalArgumentException("缓存区不得为空（CacheRegion 枚举：未登记的区域编译期不可表达）");
        }
        if (key == null || key.isBlank()) {
            throw new IllegalArgumentException("缓存键不得为空：region=" + region.code());
        }
        if (key.length() > MAX_KEY_LENGTH) {
            throw new IllegalArgumentException("缓存键长度不得超过 " + MAX_KEY_LENGTH
                    + "：region=" + region.code() + "，长度=" + key.length());
        }
        CacheRegion.requirePlainKey(key);
    }

    public String redisKey(String env) {
        return region.redisKey(env, key);
    }
}
