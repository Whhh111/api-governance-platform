package com.gov.test;

import com.gov.cache.RedisReadCacheConfiguration;
import com.gov.cache.InventoryLockConfiguration;
import org.apache.dubbo.config.spring.context.annotation.EnableDubbo;
import org.springframework.context.annotation.Import;
import org.springframework.boot.SpringApplication;
import org.springframework.boot.autoconfigure.SpringBootApplication;
import org.springframework.cloud.client.discovery.EnableDiscoveryClient;
import org.springframework.scheduling.annotation.EnableScheduling;

@SpringBootApplication
@EnableDiscoveryClient
@EnableDubbo
@Import({RedisReadCacheConfiguration.class, InventoryLockConfiguration.class})
@EnableScheduling
public class TestApiApplication {
    public static void main(String[] args) {
        SpringApplication.run(TestApiApplication.class, args);
    }
}
