package com.gov.test.mcp;

import org.springframework.beans.factory.annotation.Value;
import org.springframework.core.io.ClassPathResource;
import org.springframework.data.redis.core.StringRedisTemplate;
import org.springframework.data.redis.core.script.DefaultRedisScript;
import org.springframework.stereotype.Component;

import java.util.List;

@Component
class AssistantRateLimiter {
    private static final DefaultRedisScript<Long> ACQUIRE = new DefaultRedisScript<>();

    static {
        ACQUIRE.setLocation(new ClassPathResource("redis/assistant-rate-limit.lua"));
        ACQUIRE.setResultType(Long.class);
    }

    private final StringRedisTemplate redis;
    private final String keyPrefix;
    private final String maxRequests;
    private final String windowSeconds;

    AssistantRateLimiter(StringRedisTemplate redis,
                         @Value("${app.redis.key-prefix:api-governance:v1:}") String keyPrefix,
                         @Value("${app.qwen.rate-limit.max-requests:10}") int maxRequests,
                         @Value("${app.qwen.rate-limit.window-seconds:60}") int windowSeconds) {
        if (maxRequests < 1 || windowSeconds < 1) {
            throw new IllegalArgumentException("商城助手的请求额度和限流窗口必须为正整数");
        }
        this.redis = redis;
        this.keyPrefix = keyPrefix + "ecommerce:assistant-rate-limit:";
        this.maxRequests = Integer.toString(maxRequests);
        this.windowSeconds = Integer.toString(windowSeconds);
    }

    /** 取得请求额度时返回 0，达到额度时返回剩余等待秒数。 */
    long acquire(long userId) {
        Long remainingMillis = redis.execute(ACQUIRE, List.of(keyPrefix + userId), maxRequests, windowSeconds);
        if (remainingMillis == null) {
            throw new IllegalStateException("商城助手限流服务暂不可用，请稍后重试");
        }
        return remainingMillis == 0 ? 0 : (remainingMillis - 1) / 1000 + 1;
    }
}
