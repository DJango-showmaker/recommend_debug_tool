package com.jd.gie.content.recall.basic.operator.utils;

import com.github.benmanes.caffeine.cache.Cache;
import com.google.common.collect.Maps;
import com.jd.component.dongcache.cache.CaffeineCacheBuilder;
import com.jd.gie.framework.common.cache.CacheManager;
import lombok.Getter;
import lombok.Setter;

import java.util.Map;
import java.util.concurrent.TimeUnit;

public class CommonCacheFactory {

    public static final CommonCacheFactory.CacheConfig DEFAULT_CACHE_CONFIG = new CommonCacheFactory.CacheConfig();

    @Getter
    private static final CommonCacheFactory instance = new CommonCacheFactory();

    private static final Map<String, CommonCacheWrapper> CACHE_FACTORY = Maps.newHashMap();

    private CommonCacheFactory() {
    }

    public <K, V> CommonCacheWrapper<K, V> getCache(CommonCacheFactory.CacheConfig config) {
        if (null == config || config.getCacheName() == null || config.getCacheName().isEmpty()) {
            return null;
        }
        String name = config.getCacheName();
        if (CACHE_FACTORY.containsKey(name)) {
            return CACHE_FACTORY.get(name);
        }
        synchronized (this) {
            if (CACHE_FACTORY.containsKey(name)) {
                return CACHE_FACTORY.get(name);
            }
            Cache<K, V> tempCache = CaffeineCacheBuilder.newBuilder()
                .name(config.getCacheName())
                .maximumSize(config.maximumSize)
                .expireAfterWrite(config.expireAfterWrite, config.timeUnit)
                .expireAfterAccess(config.expireAfterAccess, config.timeUnit)
                .initialCapacity(config.initialCapacity)
                .build();
            CommonCacheWrapper<K, V> cache = new CommonCacheWrapper<>(tempCache);
            CACHE_FACTORY.put(name, cache);
            return cache;
        }
    }

    public <K, V> CommonCacheWrapper<K, V> getCache(CacheManager.CacheConfig config) {
        if (null == config || config.getCacheName() == null || config.getCacheName().isEmpty()) {
            return null;
        }
        String name = config.getCacheName();
        if (CACHE_FACTORY.containsKey(name)) {
            return CACHE_FACTORY.get(name);
        }
        synchronized (this) {
            if (CACHE_FACTORY.containsKey(name)) {
                return CACHE_FACTORY.get(name);
            }
            Cache<K, V> tempCache = CaffeineCacheBuilder.newBuilder()
                .name(config.getCacheName())
                .maximumSize(config.getMaximumSize())
                .expireAfterWrite(config.getExpireAfterWrite(), config.getTimeUnit())
                .expireAfterAccess(10, config.getTimeUnit())
                .initialCapacity(config.getInitialCapacity())
                .build();
            CommonCacheWrapper<K, V> cache = new CommonCacheWrapper<>(tempCache);
            CACHE_FACTORY.put(name, cache);
            return cache;
        }
    }

    @Getter
    @Setter
    public static class CacheConfig {

        TimeUnit timeUnit = TimeUnit.MINUTES;

        private String cacheName = "";

        private long expireAfterWrite = 5;

        private long expireAfterAccess = 10;

        private long maximumSize = 1_00_000;

        private int initialCapacity = 1_00_000;

        private boolean softValues = true;

    }

}
