package com.qst.smartbuildings.auth;

import com.qst.smartbuildings.common.AuthConst;
import com.qst.smartbuildings.entity.AdminUser;
import com.qst.smartbuildings.util.cache.CacheStore;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.stereotype.Service;

import java.util.HashMap;
import java.util.Map;
import java.util.UUID;

/**
 * 登录令牌服务：token 与用户信息存入缓存（内存 / Redis）
 */
@Service
public class TokenService {

    private final CacheStore cacheStore;
    private final long ttlSeconds;

    public TokenService(CacheStore cacheStore,
                        @Value("${app.auth.token-ttl-seconds:604800}") long ttlSeconds) {
        this.cacheStore = cacheStore;
        this.ttlSeconds = ttlSeconds;
    }

    public String createToken(AdminUser user) {
        String token = UUID.randomUUID().toString().replace("-", "");
        Map<String, Object> claims = new HashMap<>();
        claims.put("userId", user.getUserId());
        claims.put("username", user.getUsername());
        claims.put("realname", user.getRealname());
        claims.put("img", user.getImg());
        cacheStore.set(AuthConst.USER_TOKEN_HEAD + token, claims, ttlSeconds);
        return token;
    }

    @SuppressWarnings("unchecked")
    public Map<String, Object> getClaims(String token) {
        if (token == null || token.isBlank()) {
            return null;
        }
        Object value = cacheStore.get(AuthConst.USER_TOKEN_HEAD + token);
        if (value instanceof Map<?, ?> map) {
            return (Map<String, Object>) map;
        }
        return null;
    }

    public void refresh(String token, Map<String, Object> claims) {
        cacheStore.set(AuthConst.USER_TOKEN_HEAD + token, claims, ttlSeconds);
    }

    public void remove(String token) {
        if (token != null) {
            cacheStore.delete(AuthConst.USER_TOKEN_HEAD + token);
        }
    }
}
