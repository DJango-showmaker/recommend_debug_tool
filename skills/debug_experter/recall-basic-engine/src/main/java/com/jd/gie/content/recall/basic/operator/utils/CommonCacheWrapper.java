package com.jd.gie.content.recall.basic.operator.utils;

import com.github.benmanes.caffeine.cache.Cache;
import lombok.Data;
import lombok.extern.slf4j.Slf4j;

import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;

@Data
@Slf4j
public class CommonCacheWrapper<K, V> {

    private Cache<K, V> cache;

    public CommonCacheWrapper(Cache<K, V> cache) {
        this.cache = cache;
    }

    public V getIfPresent(K key) {
        return cache.getIfPresent(key);
    }

    public V get(K key, java.util.function.Function<? super K, ? extends V> mappingFunction) {
        return cache.get(key, mappingFunction);
    }

    public Map<K, V> getAllPresent(Iterable<? extends K> keys) {
        return cache.getAllPresent(keys);
    }

    public Map<K, V> getAll(Iterable<? extends K> keys,
            java.util.function.Function<? super List<K>, ? extends Map<K, V>> batchLoader) {
        Map<K, V> present = cache.getAllPresent(keys);
        Map<K, V> result = new HashMap<>(present);
        List<K> missing = new ArrayList<>(16);
        for (K k : keys) {
            if (!present.containsKey(k)) {
                missing.add(k);
            }
        }
        if (missing.isEmpty()) {
            return result;
        }
        Map<K, V> loaded = batchLoader.apply(missing);
        if (loaded != null && !loaded.isEmpty()) {
            for (Map.Entry<K, V> e : loaded.entrySet()) {
                K k = e.getKey();
                V v = e.getValue();
                if (k != null && v != null) {
                    cache.put(k, v);
                    result.put(k, v);
                }
            }
        }
        return result;
    }

    public void put(K key, V value) {
        cache.put(key, value);
    }

    public void invalidate(K key) {
        cache.invalidate(key);
    }

    public void invalidateAll(Iterable<? extends K> keys) {
        cache.invalidateAll(keys);
    }

    public void invalidateAll() {
        cache.invalidateAll();
    }

    public long estimatedSize() {
        return cache.estimatedSize();
    }

    public Map<K, V> asMap() {
        return cache.asMap();
    }

}
