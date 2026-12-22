package com.eaio.app.web;

import java.time.Instant;
import java.util.Map;
import java.util.concurrent.ConcurrentHashMap;

import com.eaio.common.api.IdempotencyStore;

public class InMemoryIdempotencyStore implements IdempotencyStore {

    private final Map<String, Entry> placeholders = new ConcurrentHashMap<>();

    @Override
    public boolean acquire(String key) {
        Entry existing = placeholders.get(key);
        if (existing != null && !existing.expired()) {
            return false;
        }
        placeholders.put(key, new Entry(false, Instant.now().plus(PROCESSING_TTL)));
        return true;
    }

    @Override
    public void complete(String key) {
        placeholders.put(key, new Entry(true, Instant.now().plus(DONE_TTL)));
    }

    @Override
    public void release(String key) {
        placeholders.remove(key);
    }


    private record Entry(boolean done, Instant expiresAt) {
        boolean expired() {
            return Instant.now().isAfter(expiresAt);
        }
    }
}
