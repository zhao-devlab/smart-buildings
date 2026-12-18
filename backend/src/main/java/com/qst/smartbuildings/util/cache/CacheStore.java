package com.qst.smartbuildings.util.cache;

import java.util.Set;

/**
 * 缓存抽象：默认使用本地内存实现，配置 app.cache.type=redis 时切换为 Redis。
 */
public interface CacheStore {

    void set(String key, Object value, long ttlSeconds);

    Object get(String key);

    void delete(String key);

    Set<String> keys(String prefix);
}
