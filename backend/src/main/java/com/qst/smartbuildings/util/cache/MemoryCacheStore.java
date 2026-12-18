package com.qst.smartbuildings.util.cache;

import org.springframework.boot.autoconfigure.condition.ConditionalOnProperty;
import org.springframework.stereotype.Component;

import java.util.HashSet;
import java.util.Map;
import java.util.Set;
import java.util.concurrent.ConcurrentHashMap;

/**
 * 本地内存缓存（默认实现，无需安装 Redis 即可运行）
 */
@Component
@ConditionalOnProperty(name = "app.cache.type", havingValue = "memory", matchIfMissing = true)
public class MemoryCacheStore implements CacheStore {

    private record Entry(Object value, long expireAt) {
        boolean expired() {
            return expireAt > 0 && System.currentTimeMillis() > expireAt;
        }
    }

    private final Map<String, Entry> store = new ConcurrentHashMap<>();

    @Override
    public void set(String key, Object value, long ttlSeconds) {
        long expireAt = ttlSeconds > 0 ? System.currentTimeMillis() + ttlSeconds * 1000 : 0;
        store.put(key, new Entry(value, expireAt));
    }

    @Override
    public Object get(String key) {
        Entry entry = store.get(key);
        if (entry == null) {
            return null;
        }
        if (entry.expired()) {
            store.remove(key);
            return null;
        }
        return entry.value();
    }

    @Override
    public void delete(String key) {
        store.remove(key);
    }

    @Override
    public Set<String> keys(String prefix) {
        Set<String> result = new HashSet<>();
        store.forEach((k, v) -> {
            if (k.startsWith(prefix)) {
                if (v.expired()) {
                    store.remove(k);
                } else {
                    result.add(k);
                }
            }
        });
        return result;
    }
}
