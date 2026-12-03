package com.gov.logistics;

import com.gov.cache.RedisReadCacheConfiguration;
import org.apache.dubbo.config.spring.context.annotation.EnableDubbo;
import org.springframework.boot.SpringApplication;
import org.springframework.boot.autoconfigure.SpringBootApplication;
import org.springframework.cloud.client.discovery.EnableDiscoveryClient;
import org.springframework.context.annotation.Import;
import org.springframework.scheduling.annotation.EnableScheduling;

@SpringBootApplication
@EnableDiscoveryClient
@EnableDubbo
@EnableScheduling
@Import(RedisReadCacheConfiguration.class)
public class LogisticsApiApplication {
    public static void main(String[] args) {
        SpringApplication.run(LogisticsApiApplication.class, args);
    }
}
