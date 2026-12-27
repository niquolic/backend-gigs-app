package com.example.backendgigsapp.security;

import com.github.benmanes.caffeine.cache.Cache;
import com.github.benmanes.caffeine.cache.Caffeine;

import java.time.Duration;
import java.util.Locale;
import java.util.concurrent.atomic.AtomicInteger;

/** Counts attempts per key, ignoring case. In memory, like the caches: the backend runs as one instance. */
public abstract class RateLimiter {

    private final int maxAttempts;
    private final Cache<String, AtomicInteger> counts;

    /** The window starts with the first attempt: later ones do not make it longer. */
    protected RateLimiter(int maxAttempts, Duration window) {
        this.maxAttempts = maxAttempts;
        this.counts = Caffeine.newBuilder().expireAfterWrite(window).maximumSize(100_000).build();
    }

    /** Counts first, then answers: simultaneous attempts cannot go over the limit. */
    public boolean tryAcquire(String key) {
        return counts.get(normalize(key), missing -> new AtomicInteger()).incrementAndGet() <= maxAttempts;
    }

    public void reset(String key) {
        counts.invalidate(normalize(key));
    }

    private static String normalize(String key) {
        return key.trim().toLowerCase(Locale.ROOT);
    }
}
