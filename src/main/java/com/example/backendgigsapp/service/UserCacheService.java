package com.example.backendgigsapp.service;

import com.github.benmanes.caffeine.cache.Cache;
import org.springframework.cache.CacheManager;
import org.springframework.cache.caffeine.CaffeineCache;
import org.springframework.stereotype.Service;

import java.util.UUID;

/**
 * Cache keys are either "userId" or "userId:something" (page, year), so that
 * all the entries of one user can be removed without touching other users.
 */
@Service
public class UserCacheService {

    private final CacheManager cacheManager;

    public UserCacheService(CacheManager cacheManager) {
        this.cacheManager = cacheManager;
    }

    public void evictUser(UUID userId) {
        String id = userId.toString();
        for (String name : cacheManager.getCacheNames()) {
            var cache = cacheManager.getCache(name);
            if (cache instanceof CaffeineCache caffeineCache) {
                Cache<Object, Object> entries = caffeineCache.getNativeCache();
                entries.asMap().keySet().removeIf(key ->
                        key.toString().equals(id) || key.toString().startsWith(id + ":"));
            } else if (cache != null) {
                // Other providers cannot list their keys: clear everything rather than serve stale data.
                cache.clear();
            }
        }
    }
}
