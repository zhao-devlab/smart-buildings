package com.qst.smartbuildings.util.cache;

import com.qst.smartbuildings.util.RedisClient;
import org.springframework.boot.autoconfigure.condition.ConditionalOnProperty;
import org.springframework.stereotype.Component;

import java.util.Set;
import java.util.concurrent.TimeUnit;

/**
 * Redis 缓存实现，配置 app.cache.type=redis 后启用
 */
@Component
@ConditionalOnProperty(name = "app.cache.type", havingValue = "redis")
public class RedisCacheStore implements CacheStore {

    private final RedisClient redisClient;

    public RedisCacheStore(RedisClient redisClient) {
        this.redisClient = redisClient;
    }

    @Override
    public void set(String key, Object value, long ttlSeconds) {
        redisClient.set(key, value, ttlSeconds, TimeUnit.SECONDS);
    }

    @Override
    public Object get(String key) {
        return redisClient.get(key);
    }

    @Override
    public void delete(String key) {
        redisClient.delete(key);
    }

    @Override
    public Set<String> keys(String prefix) {
        return redisClient.getKeysByPrefix(prefix);
    }
}
