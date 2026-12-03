package com.gov.cache;

import org.redisson.Redisson;
import org.redisson.api.RedissonClient;
import org.redisson.config.Config;
import org.springframework.beans.factory.ObjectProvider;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.boot.autoconfigure.data.redis.RedisProperties;
import org.springframework.boot.context.properties.EnableConfigurationProperties;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;
import org.springframework.context.annotation.Lazy;

@Configuration(proxyBeanMethods = false)
@EnableConfigurationProperties(RedisProperties.class)
public class InventoryLockConfiguration {

    @Lazy
    @Bean(destroyMethod = "shutdown")
    RedissonClient inventoryRedissonClient(RedisProperties properties) {
        Config config = new Config();
        var server = config.useSingleServer()
                .setAddress((properties.getSsl().isEnabled() ? "rediss://" : "redis://")
                        + properties.getHost() + ":" + properties.getPort())
                .setDatabase(properties.getDatabase())
                .setConnectionMinimumIdleSize(1)
                .setSubscriptionConnectionMinimumIdleSize(1)
                .setRetryAttempts(0);
        if (properties.getUsername() != null && !properties.getUsername().isBlank()) {
            server.setUsername(properties.getUsername());
        }
        if (properties.getPassword() != null && !properties.getPassword().isEmpty()) {
            server.setPassword(properties.getPassword());
        }
        if (properties.getConnectTimeout() != null) {
            server.setConnectTimeout(Math.toIntExact(properties.getConnectTimeout().toMillis()));
        }
        if (properties.getTimeout() != null) {
            server.setTimeout(Math.toIntExact(properties.getTimeout().toMillis()));
        }
        return Redisson.create(config);
    }

    @Bean
    InventoryLocks inventoryLocks(ObjectProvider<RedissonClient> client,
                                  @Value("${app.redis.key-prefix:api-governance:v1:}") String keyPrefix) {
        return new InventoryLocks(client, keyPrefix);
    }
}
