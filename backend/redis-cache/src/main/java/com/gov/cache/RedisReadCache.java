package com.gov.cache;

import com.fasterxml.jackson.core.JsonProcessingException;
import com.fasterxml.jackson.core.type.TypeReference;
import com.fasterxml.jackson.databind.DeserializationFeature;
import com.fasterxml.jackson.databind.ObjectMapper;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.dao.DataAccessException;
import org.springframework.data.redis.core.StringRedisTemplate;

import java.time.Duration;
import java.util.function.Supplier;

/** 公共目录查询的旁路缓存。缓存故障时由数据库继续提供结果。 */
public class RedisReadCache {

    private static final Logger log = LoggerFactory.getLogger(RedisReadCache.class);
    private static final long FAILURE_BACKOFF_MILLIS = 5000;
    private final StringRedisTemplate redis;
    private final ObjectMapper json;
    private final boolean enabled;
    private final String keyPrefix;
    private volatile long retryAfter;

    public RedisReadCache(StringRedisTemplate redis, ObjectMapper json, boolean enabled, String keyPrefix) {
        this.redis = redis;
        this.json = json;
        this.enabled = enabled;
        this.keyPrefix = keyPrefix;
    }

    public <T> T get(String key, Duration ttl, TypeReference<T> type, Supplier<T> query) {
        if (!enabled || System.currentTimeMillis() < retryAfter) return query.get();
        String redisKey = keyPrefix + key;
        try {
            String cached = redis.opsForValue().get(redisKey);
            if (cached != null) {
                return json.readerFor(type)
                        .with(DeserializationFeature.USE_BIG_DECIMAL_FOR_FLOATS).readValue(cached);
            }
        } catch (DataAccessException e) {
            deferRedis(e);
            return query.get();
        } catch (JsonProcessingException e) {
            log.debug("缓存 {} 解析失败，将从数据库刷新", key);
        }

        T result = query.get();
        if (result == null) return null;
        try {
            redis.opsForValue().set(redisKey, json.writeValueAsString(result), ttl);
        } catch (DataAccessException e) {
            deferRedis(e);
        } catch (JsonProcessingException e) {
            log.debug("缓存 {} 序列化失败", key);
        }
        return result;
    }

    private void deferRedis(DataAccessException failure) {
        retryAfter = System.currentTimeMillis() + FAILURE_BACKOFF_MILLIS;
        log.debug("Redis 暂不可用，目录查询回源数据库", failure);
    }
}
