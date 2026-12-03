package com.gov.cache;

import com.fasterxml.jackson.databind.ObjectMapper;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;
import org.springframework.data.redis.core.StringRedisTemplate;

@Configuration(proxyBeanMethods = false)
public class RedisReadCacheConfiguration {

    @Bean
    RedisReadCache redisReadCache(StringRedisTemplate redis, ObjectMapper json,
                                  @Value("${app.redis.enabled:true}") boolean enabled,
                                  @Value("${app.redis.key-prefix:api-governance:v1:}") String keyPrefix) {
        return new RedisReadCache(redis, json, enabled, keyPrefix);
    }
}
